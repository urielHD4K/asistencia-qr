#!/usr/bin/env bash
# Destruye el stack asistenciaqr-<env> y lo que queda fuera de él (SSM, logs).
#
# Uso: scripts/destroy.sh [dev|prod] [--force] [--dry-run] [--include-retained]
#
# En prod la tabla DynamoDB, el bucket web y el User Pool (DeletionProtection)
# tienen DeletionPolicy Retain. Con --include-retained también se borran
# (desactiva la protección del User Pool, borra la tabla, vacía y borra el
# bucket web); sin él se imprimen los comandos para borrarlos a mano.
# El Budget es parte del stack y se borra con él. Idempotente.
set -euo pipefail

ENVIRONMENT=dev
FORCE=0
DRY_RUN=0
INCLUDE_RETAINED=0
for arg in "$@"; do
  case "$arg" in
    dev|prod) ENVIRONMENT="$arg" ;;
    -Force|--force|-f) FORCE=1 ;;
    -DryRun|--dry-run) DRY_RUN=1 ;;
    -IncludeRetained|--include-retained) INCLUDE_RETAINED=1 ;;
    -h|--help) sed -n '2,10p' "$0"; exit 0 ;;
    *) echo "Argumento no válido: $arg" >&2; exit 2 ;;
  esac
done

REGION=us-east-1
STACK="asistenciaqr-${ENVIRONMENT}"
SSM_PARAM="/asistenciaqr/${ENVIRONMENT}/qr-signing-key"
LOG_GROUPS=("/aws/lambda/asistenciaqr-${ENVIRONMENT}-api" "/aws/apigateway/asistenciaqr-${ENVIRONMENT}-http-api")
NOT_FOUND='does not exist|NotFound|NoSuchBucket|ResourceNotFoundException|ParameterNotFound|UserPoolNotFound|NoSuchEntity'
IS_PROD=0; [[ "$ENVIRONMENT" == prod ]] && IS_PROD=1

step() { printf '\033[36m==> %s\033[0m\n' "$*"; }
info() { printf '    %s\n' "$*"; }
warn() { printf '\033[33mAVISO: %s\033[0m\n' "$*"; }

# aws_run [--allow-fail] args...  -> stdout en AWS_OUT; código 0 ok, 3 no existe,
# 1 otro error (solo con --allow-fail; si no, termina el script).
AWS_OUT=""
aws_run() {
  local allow=0
  if [[ "${1:-}" == --allow-fail ]]; then allow=1; shift; fi
  if (( DRY_RUN )); then info "[dry-run] aws $* --region $REGION"; AWS_OUT=""; return 0; fi
  local rc=0
  AWS_OUT="$(aws "$@" --region "$REGION" 2>&1)" || rc=$?
  (( rc == 0 )) && return 0
  if grep -Eq "$NOT_FOUND" <<<"$AWS_OUT"; then return 3; fi
  (( allow )) && return 1
  echo "Falló: aws $* --region $REGION" >&2
  echo "$AWS_OUT" >&2
  exit 1
}

clear_bucket() {
  local bucket="$1"; [[ -z "$bucket" ]] && return 0
  step "Vaciando el bucket s3://$bucket (objetos y versiones)"
  if (( DRY_RUN )); then
    info "[dry-run] aws s3api list-object-versions --bucket $bucket ... + delete-objects (repetir hasta vaciar)"
    return 0
  fi
  if ! aws_run --allow-fail s3api head-bucket --bucket "$bucket"; then info "El bucket no existe; nada que vaciar."; return 0; fi
  local total=0 kind payload n
  while :; do
    n=0
    for kind in Versions DeleteMarkers; do
      aws_run s3api list-object-versions --bucket "$bucket" --max-keys 1000 \
        --query "{Objects: ${kind}[].{Key:Key,VersionId:VersionId}, Quiet: \`true\`}" --output json
      payload="$AWS_OUT"
      if [[ "$payload" != *'"Objects": null'* && "$payload" != *'"Objects": []'* ]]; then
        local tmp; tmp="$(mktemp)"
        printf '%s' "$payload" >"$tmp"
        aws_run s3api delete-objects --bucket "$bucket" --delete "file://$tmp" || true
        rm -f "$tmp"
        n=$((n + $(grep -o '"Key"' <<<"$payload" | wc -l)))
      fi
    done
    (( n == 0 )) && break
    total=$((total + n))
  done
  info "Borrados $total objetos/versiones."
}

remove_bucket() {
  local bucket="$1"; [[ -z "$bucket" ]] && return 0
  clear_bucket "$bucket"
  step "Borrando el bucket s3://$bucket"
  aws_run s3api delete-bucket --bucket "$bucket" || info "Ya no existía."
}

if (( ! DRY_RUN )) && ! command -v aws >/dev/null 2>&1; then
  echo "No se encontró la AWS CLI (aws) en el PATH." >&2; exit 1
fi
if (( INCLUDE_RETAINED && ! IS_PROD )); then
  warn "--include-retained solo aplica a prod; en dev todo se borra con el stack."
fi

printf '\033[35mDestruir el stack %s en %s%s\033[0m\n' "$STACK" "$REGION" "$( (( DRY_RUN )) && echo ' (DRY-RUN: no se ejecuta nada)')"
if (( IS_PROD )); then
  if (( INCLUDE_RETAINED )); then
    warn "PROD con --include-retained: se BORRARÁN también la tabla asistenciaqr-prod (todos los datos), el bucket web y el User Pool (todas las cuentas). No hay vuelta atrás."
  else
    warn "PROD: la tabla DynamoDB, el bucket web y el User Pool tienen DeletionPolicy Retain y se CONSERVARÁN. Para borrarlos también, usa --include-retained o los comandos que se imprimen al final."
  fi
fi

if (( ! FORCE && ! DRY_RUN )); then
  read -r -p "Escribe el nombre del stack ($STACK) para confirmar: " answer
  [[ "$answer" == "$STACK" ]] || { echo "Cancelado: el nombre no coincide."; exit 1; }
fi

# 1. Outputs del stack
step "Leyendo los outputs del stack $STACK"
STACK_EXISTS=1
FILES_BUCKET="" WEB_BUCKET="" USER_POOL_ID="" TABLE_NAME="$STACK"
output() {
  aws_run cloudformation describe-stacks --stack-name "$STACK" \
    --query "Stacks[0].Outputs[?OutputKey=='$1'].OutputValue | [0]" --output text
  [[ "$AWS_OUT" == None ]] && AWS_OUT=""
  printf '%s' "$AWS_OUT"
}
if (( DRY_RUN )); then
  aws_run cloudformation describe-stacks --stack-name "$STACK"
  FILES_BUCKET="<FilesBucketName>" WEB_BUCKET="<FrontendBucketName>" USER_POOL_ID="<UserPoolId>"
else
  rc=0; aws_run cloudformation describe-stacks --stack-name "$STACK" --query 'Stacks[0].StackStatus' --output text || rc=$?
  if (( rc == 3 )); then
    STACK_EXISTS=0
    info "El stack no existe; se limpiará lo que quede (SSM y logs)."
  else
    info "Estado: $AWS_OUT"
    FILES_BUCKET="$(output FilesBucketName)"
    WEB_BUCKET="$(output FrontendBucketName)"
    USER_POOL_ID="$(output UserPoolId)"
    t="$(output TableName)"; [[ -n "$t" ]] && TABLE_NAME="$t"
    info "FilesBucketName: ${FILES_BUCKET:-?}  FrontendBucketName: ${WEB_BUCKET:-?}  TableName: $TABLE_NAME  UserPoolId: ${USER_POOL_ID:-?}"
  fi
fi

# 2. Vaciar buckets
if (( STACK_EXISTS )); then
  clear_bucket "$FILES_BUCKET"
  if (( ! IS_PROD || INCLUDE_RETAINED )); then
    clear_bucket "$WEB_BUCKET"
  elif [[ -n "$WEB_BUCKET" ]]; then
    info "Se conserva el contenido del bucket web $WEB_BUCKET (Retain en prod)."
  fi
fi

# 3. Borrar el stack (incluye el Budget)
if (( STACK_EXISTS )); then
  step "Borrando el stack $STACK (incluye el Budget y las alarmas); puede tardar varios minutos por CloudFront"
  aws_run cloudformation delete-stack --stack-name "$STACK"
  step "Esperando a que termine el borrado"
  rc=0; aws_run --allow-fail cloudformation wait stack-delete-complete --stack-name "$STACK" || rc=$?
  if (( rc == 1 )); then
    echo "El borrado del stack falló. Revisa: aws cloudformation describe-stack-events --stack-name $STACK --region $REGION" >&2
    echo "$AWS_OUT" >&2
    exit 1
  fi
  info "Stack borrado."
fi

# 4. Recursos retenidos (solo prod)
if (( IS_PROD )); then
  if (( INCLUDE_RETAINED )); then
    step "Borrando recursos retenidos de prod"
    if [[ -n "$USER_POOL_ID" ]]; then
      info "Desactivando la protección de borrado del User Pool $USER_POOL_ID"
      if aws_run cognito-idp update-user-pool --user-pool-id "$USER_POOL_ID" --deletion-protection INACTIVE; then
        aws_run cognito-idp delete-user-pool --user-pool-id "$USER_POOL_ID"
        info "User Pool borrado."
      else
        info "El User Pool ya no existía."
      fi
    else
      warn "No se conoce el UserPoolId (el stack ya no existía). Búscalo con: aws cognito-idp list-user-pools --max-results 60 --region $REGION"
    fi
    info "Borrando la tabla $TABLE_NAME"
    if aws_run dynamodb delete-table --table-name "$TABLE_NAME"; then
      aws_run dynamodb wait table-not-exists --table-name "$TABLE_NAME"
      info "Tabla borrada."
    else
      info "La tabla ya no existía."
    fi
    if [[ -n "$WEB_BUCKET" ]]; then remove_bucket "$WEB_BUCKET"
    else warn "No se conoce el bucket web (el stack ya no existía). Búscalo con: aws s3 ls | grep asistenciaqr-prod"; fi
  else
    step "Recursos conservados en prod (Retain). Para borrarlos a mano:"
    if [[ -n "$USER_POOL_ID" ]]; then
      info "aws cognito-idp update-user-pool --user-pool-id $USER_POOL_ID --deletion-protection INACTIVE --region $REGION"
      info "aws cognito-idp delete-user-pool --user-pool-id $USER_POOL_ID --region $REGION"
    fi
    info "aws dynamodb delete-table --table-name $TABLE_NAME --region $REGION"
    [[ -n "$WEB_BUCKET" ]] && info "aws s3 rm s3://$WEB_BUCKET --recursive && aws s3api delete-bucket --bucket $WEB_BUCKET --region $REGION"
    info "O vuelve a ejecutar: scripts/destroy.sh prod --include-retained"
  fi
fi

# 5. Parámetro SSM
step "Borrando el parámetro SSM $SSM_PARAM"
aws_run ssm delete-parameter --name "$SSM_PARAM" || info "No existía."

# 6. LogGroups
for lg in "${LOG_GROUPS[@]}"; do
  step "Borrando el LogGroup $lg si quedó"
  aws_run logs delete-log-group --log-group-name "$lg" || info "No existía."
done

# 7. Verificación
step "Verificando que no queden recursos"
if (( DRY_RUN )); then
  aws_run cloudformation describe-stacks --stack-name "$STACK"
  aws_run resourcegroupstaggingapi get-resources --tag-filters Key=project,Values=asistenciaqr "Key=environment,Values=$ENVIRONMENT"
  printf '\033[32mDRY-RUN terminado. No se ejecutó nada.\033[0m\n'
  exit 0
fi
OK=1
if aws_run --allow-fail cloudformation describe-stacks --stack-name "$STACK"; then
  OK=0; warn "El stack $STACK todavía existe."
else
  info "describe-stacks: el stack ya no existe."
fi
aws_run resourcegroupstaggingapi get-resources --tag-filters Key=project,Values=asistenciaqr "Key=environment,Values=$ENVIRONMENT" \
  --query 'ResourceTagMappingList[].ResourceARN' --output text
LEFT="$(tr -s '[:space:]' '\n' <<<"$AWS_OUT" | grep -v -e '^$' -e '^None$' || true)"
if [[ -n "$LEFT" ]]; then
  OK=0
  warn "Quedan recursos etiquetados (puede ser retención en prod o un retraso de unos minutos del índice de etiquetas):"
  sed 's/^/    /' <<<"$LEFT"
else
  info "get-resources: sin recursos etiquetados project=asistenciaqr environment=$ENVIRONMENT."
fi

if (( OK )); then
  printf '\033[32mListo: %s destruido. El Budget se borró con el stack y los costos se detienen.\033[0m\n' "$STACK"
else
  printf '\033[33mTerminado con avisos: revisa los recursos listados. Lo que siga existiendo puede generar costos.\033[0m\n'
fi
