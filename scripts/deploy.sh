#!/usr/bin/env bash
# Despliega Asistencia QR en AWS (backend con SAM + frontend en S3/CloudFront).
# Uso: scripts/deploy.sh [dev|prod] [--alert-email correo] [--skip-build] [--dry-run] [--wait] [--yes]
#      (también acepta ALERT_EMAIL como variable de entorno)
set -euo pipefail

ENVIRONMENT="dev"
ALERT_EMAIL="${ALERT_EMAIL:-}"
SKIP_BUILD=0
DRY_RUN=0
WAIT=0
# --yes o CI=true: sin preguntas (para GitHub Actions; la aprobación de prod la exige el Environment).
ASSUME_YES=0
[[ "${CI:-}" == "true" ]] && ASSUME_YES=1

while [[ $# -gt 0 ]]; do
  case "$1" in
    dev|prod) ENVIRONMENT="$1" ;;
    --alert-email) ALERT_EMAIL="${2:?Falta el valor de --alert-email}"; shift ;;
    --skip-build) SKIP_BUILD=1 ;;
    --dry-run) DRY_RUN=1 ;;
    --wait) WAIT=1 ;;
    --yes) ASSUME_YES=1 ;;
    -h|--help) sed -n '2,4p' "$0"; exit 0 ;;
    *) echo "Argumento no reconocido: $1" >&2; exit 2 ;;
  esac
  shift
done

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
INFRA_DIR="$ROOT/infra"
BACKEND_DIR="$ROOT/backend"
FRONTEND_DIR="$ROOT/frontend"
PARAMS_FILE="$INFRA_DIR/params/$ENVIRONMENT.json"
STACK_NAME="asistenciaqr-$ENVIRONMENT"
REGION="${AWS_REGION:-${AWS_DEFAULT_REGION:-us-east-1}}"
SSM_KEY_NAME="/asistenciaqr/$ENVIRONMENT/qr-signing-key"

step() { printf '\n==> %s\n' "$1"; }
info() { printf '    %s\n' "$1"; }
# run <dir> <cmd...>: ejecuta en <dir>; en dry-run solo imprime.
run() {
  local dir="$1"; shift
  if [[ $DRY_RUN -eq 1 ]]; then info "[dry-run] ($dir) $*"; return 0; fi
  (cd "$dir" && "$@")
}

[[ $DRY_RUN -eq 1 ]] && echo "MODO DRY-RUN: solo se imprimen los pasos, no se toca AWS ni se compila nada."
echo "Ambiente: $ENVIRONMENT | Stack: $STACK_NAME | Región: $REGION"

# 1. Herramientas e identidad
step "1/7 Verificando herramientas (aws, sam, java 21, mvn, node) e identidad de AWS"
TOOLS=(aws sam node npm)
[[ $SKIP_BUILD -eq 0 ]] && TOOLS+=(java mvn)
for t in "${TOOLS[@]}"; do
  if command -v "$t" >/dev/null 2>&1; then info "OK: $t"
  elif [[ $DRY_RUN -eq 1 ]]; then info "AVISO: no se encontró '$t' (se ignora en dry-run)"
  else echo "No se encontró '$t' en el PATH. Instálalo antes de desplegar." >&2; exit 1; fi
done
if [[ $SKIP_BUILD -eq 0 ]] && command -v java >/dev/null 2>&1; then
  JAVA_VERSION="$(java -version 2>&1 | head -n1)"
  if [[ ! "$JAVA_VERSION" =~ \"21[.\"] ]]; then
    if [[ $DRY_RUN -eq 1 ]]; then info "AVISO: se requiere Java 21; detectado: $JAVA_VERSION"
    else echo "Se requiere Java 21; detectado: $JAVA_VERSION" >&2; exit 1; fi
  else info "OK: $JAVA_VERSION"; fi
fi
if [[ $DRY_RUN -eq 1 ]]; then
  info "[dry-run] Se omite aws sts get-caller-identity (no se usan credenciales)."
else
  read -r ACCOUNT ARN < <(aws sts get-caller-identity --query '[Account,Arn]' --output text)
  info "Cuenta: $ACCOUNT | Usuario/rol: $ARN | Región: $REGION"
  if [[ "$ENVIRONMENT" == "prod" && $ASSUME_YES -eq 0 ]]; then
    read -r -p "Vas a desplegar PRODUCCIÓN en la cuenta $ACCOUNT. Escribe 'si' para continuar: " ANSWER
    [[ "$ANSWER" == "si" ]] || { echo "Despliegue cancelado por el usuario." >&2; exit 1; }
  fi
fi

STACK_EXISTS=0
if [[ $DRY_RUN -eq 0 ]] && aws cloudformation describe-stacks --stack-name "$STACK_NAME" --region "$REGION" >/dev/null 2>&1; then
  STACK_EXISTS=1
fi
if [[ -z "$ALERT_EMAIL" && $STACK_EXISTS -eq 0 ]]; then
  if [[ $DRY_RUN -eq 1 ]]; then info "AVISO: falta --alert-email / ALERT_EMAIL (obligatorio en el primer despliegue)."
  else echo "Primer despliegue: indica el correo de alertas con --alert-email o ALERT_EMAIL." >&2; exit 1; fi
fi

# 2. Clave HMAC en SSM
step "2/7 Asegurando la clave HMAC de los QR en SSM ($SSM_KEY_NAME)"
if [[ $DRY_RUN -eq 1 ]]; then
  info "[dry-run] Si no existe, se crearía como SecureString con 32 bytes aleatorios (no se imprime ni se guarda)."
else
  COUNT="$(aws ssm describe-parameters --region "$REGION" --parameter-filters "Key=Name,Values=$SSM_KEY_NAME" --query 'length(Parameters)' --output text)"
  if [[ "$COUNT" -gt 0 ]]; then
    info "La clave ya existe; no se modifica."
  else
    TMP="$(umask 077 && mktemp)"
    trap 'rm -f "$TMP"' EXIT
    # El valor va directo al archivo (permisos 600), nunca a una variable ni a la consola.
    head -c 32 /dev/urandom | base64 | tr -d '\n' > "$TMP"
    aws ssm put-parameter --region "$REGION" --name "$SSM_KEY_NAME" --type SecureString \
      --value "file://$TMP" --no-overwrite --query Version --output text >/dev/null
    rm -f "$TMP"
    info "Clave creada (valor no mostrado)."
  fi
fi

# 3. Compilación
step "3/7 Compilando el backend (Maven) y construyendo la plantilla (sam build)"
if [[ $SKIP_BUILD -eq 1 ]]; then
  info "Se omite por --skip-build (se usa el último .aws-sam/build)."
else
  run "$BACKEND_DIR" mvn -B -DskipTests package
  run "$INFRA_DIR" sam build -t template.yaml --config-env "$ENVIRONMENT"
fi

# 4. sam deploy
step "4/7 Desplegando el stack $STACK_NAME (sam deploy --config-env $ENVIRONMENT)"
OVERRIDES=("Environment=$ENVIRONMENT")
# Convierte params/<env>.json a Clave=valor, omitiendo vacíos y Environment (ya incluido).
while IFS= read -r kv; do
  [[ -n "$kv" ]] && OVERRIDES+=("$kv")
done < <(node -e '
  const p = require(process.argv[1]);
  for (const [k, v] of Object.entries(p)) {
    if (k !== "Environment" && v !== null && String(v) !== "") console.log(`${k}=${v}`);
  }' "$PARAMS_FILE")
if [[ -n "$ALERT_EMAIL" ]]; then OVERRIDES+=("AlertEmail=$ALERT_EMAIL")
else info "Sin AlertEmail: se conserva el valor anterior del stack."; fi
DEPLOY_FLAGS=()
# samconfig de prod tiene confirm_changeset=true; en modo --yes no hay quien confirme.
[[ $ASSUME_YES -eq 1 ]] && DEPLOY_FLAGS+=(--no-confirm-changeset)
run "$INFRA_DIR" sam deploy --config-env "$ENVIRONMENT" "${DEPLOY_FLAGS[@]}" --parameter-overrides "${OVERRIDES[@]}"

# 5. Outputs
step "5/7 Leyendo las salidas del stack"
KEYS=(ApiUrl UserPoolId UserPoolClientId FrontendBucketName DistributionId FrontendUrl)
declare -A OUT
if [[ $DRY_RUN -eq 1 ]]; then
  run "$ROOT" aws cloudformation describe-stacks --stack-name "$STACK_NAME" --region "$REGION" --query 'Stacks[0].Outputs'
  for k in "${KEYS[@]}"; do OUT[$k]="<$k>"; done
else
  while IFS=$'\t' read -r k v; do OUT[$k]="$v"; done < <(
    aws cloudformation describe-stacks --stack-name "$STACK_NAME" --region "$REGION" \
      --query 'Stacks[0].Outputs[].[OutputKey,OutputValue]' --output text)
  for k in "${KEYS[@]}"; do
    [[ -n "${OUT[$k]:-}" ]] || { echo "Falta la salida '$k' en el stack." >&2; exit 1; }
    info "$k = ${OUT[$k]}"
  done
fi

# 6. Frontend (variables solo en el entorno del proceso; no se escribe .env)
step "6/7 Compilando el frontend y subiéndolo a S3"
API_URL="${OUT[ApiUrl]%/}"
VITE_ENV=(
  "VITE_API_URL=$API_URL"
  "VITE_AUTH_MODE=cognito"
  "VITE_COGNITO_USER_POOL_ID=${OUT[UserPoolId]}"
  "VITE_COGNITO_CLIENT_ID=${OUT[UserPoolClientId]}"
  "VITE_COGNITO_REGION=$REGION"
  "VITE_PUBLIC_URL=${OUT[FrontendUrl]%/}"
)
[[ $SKIP_BUILD -eq 0 ]] && run "$FRONTEND_DIR" npm ci
run "$FRONTEND_DIR" env "${VITE_ENV[@]}" npm run build
BUCKET="s3://${OUT[FrontendBucketName]}"
DIST="$FRONTEND_DIR/dist"
run "$ROOT" aws s3 sync "$DIST" "$BUCKET" --delete --exclude index.html --exclude og-image.png --exclude favicon.svg \
  --cache-control "public,max-age=31536000,immutable" --region "$REGION"
run "$ROOT" aws s3 cp "$DIST/index.html" "$BUCKET/index.html" \
  --cache-control no-cache --content-type "text/html; charset=utf-8" --region "$REGION"

# Archivos fuera de /assets/ (sin hash en el nombre) pueden cambiar: cache de 1 dia.
run "$ROOT" aws s3 cp "$DIST/og-image.png" "$BUCKET/og-image.png" \
  --cache-control "public,max-age=86400" --content-type image/png --region "$REGION"
run "$ROOT" aws s3 cp "$DIST/favicon.svg" "$BUCKET/favicon.svg" \
  --cache-control "public,max-age=86400" --content-type image/svg+xml --region "$REGION"
# 7. CloudFront
step "7/7 Invalidando la caché de CloudFront (/index.html y /)"
if [[ $DRY_RUN -eq 1 ]]; then
  run "$ROOT" aws cloudfront create-invalidation --distribution-id "${OUT[DistributionId]}" --paths /index.html / /og-image.png /favicon.svg
  [[ $WAIT -eq 1 ]] && run "$ROOT" aws cloudfront wait invalidation-completed --distribution-id "${OUT[DistributionId]}" --id "<id>"
else
  INV_ID="$(aws cloudfront create-invalidation --distribution-id "${OUT[DistributionId]}" \
    --paths /index.html / /og-image.png /favicon.svg --query Invalidation.Id --output text)"
  if [[ $WAIT -eq 1 ]]; then
    info "Esperando a que termine la invalidación..."
    aws cloudfront wait invalidation-completed --distribution-id "${OUT[DistributionId]}" --id "$INV_ID"
  fi
fi

printf '\nDespliegue terminado.\n'
echo "URL de la aplicación: ${OUT[FrontendUrl]}"
echo "Recordatorios:"
echo "  - Confirma la suscripción SNS en el correo de alertas (enlace \"Confirm subscription\")."
echo "  - Crea el primer docente en Cognito, p. ej.: aws cognito-idp admin-create-user --user-pool-id ${OUT[UserPoolId]} --username correo@dominio.com --region $REGION"
