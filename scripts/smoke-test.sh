#!/usr/bin/env bash
# Prueba de humo posterior al despliegue de Asistencia QR (solo dev).
# Crea un docente temporal en Cognito, recorre el flujo principal contra el API
# desplegado y limpia siempre (grupo + usuario). Sale con código 1 si algún paso falla.
# El token se obtiene con ADMIN_USER_PASSWORD_AUTH sobre el App Client "smoke",
# que solo existe en dev (output SmokeClientId); el cliente público sigue siendo solo SRP.
# Uso: ./scripts/smoke-test.sh [dev] [--dry-run|-DryRun]
set -euo pipefail

ENVIRONMENT=dev
DRY_RUN=0
for a in "$@"; do
  case "$a" in
    dev|prod) ENVIRONMENT="$a" ;;
    --dry-run|-DryRun) DRY_RUN=1 ;;
    *) echo "Argumento no reconocido: $a" >&2; exit 2 ;;
  esac
done
STACK="asistenciaqr-$ENVIRONMENT"
REGION="${AWS_REGION:-${AWS_DEFAULT_REGION:-us-east-1}}"
STAMP="$(date -u +%Y%m%d%H%M%S)"
USER_NAME="smoke-$STAMP@example.com"
STEPS=(
  'Frontend GET / -> 200 HTML' 'Crear grupo -> 201' 'Agregar alumno -> 201' 'Iniciar sesión (2 min) -> 201'
  'Pedir QR -> 200' 'GET /public/sessions -> 200' 'POST /public/attendance -> 201' 'Repetir asistencia -> 409'
  'Dashboard -> 200' 'Reporte XLSX -> 201' 'Descargar reporte -> 200' 'Sin token -> 401' 'Preflight CORS -> 200'
  'GET /public/health -> 200 status ok'
)

echo "Ambiente: $ENVIRONMENT | Stack: $STACK | Región: $REGION"
if [[ "$ENVIRONMENT" != dev ]]; then
  echo 'La prueba de humo solo corre en dev: el App Client "smoke" no existe en prod.' >&2
  exit 1
fi
if (( DRY_RUN )); then
  echo 'MODO DRY-RUN: no se llama a AWS ni al API.'
  echo "  [dry-run] aws cloudformation describe-stacks --stack-name $STACK (ApiUrl, UserPoolId, UserPoolClientId, SmokeClientId, FrontendUrl)"
  echo "  [dry-run] aws cognito-idp admin-create-user --username $USER_NAME --message-action SUPPRESS"
  echo '  [dry-run] aws cognito-idp admin-set-user-password --permanent (contraseña aleatoria, no se imprime)'
  echo '  [dry-run] aws cognito-idp admin-initiate-auth --auth-flow ADMIN_USER_PASSWORD_AUTH --client-id <SmokeClientId>'
  i=1; for s in "${STEPS[@]}"; do printf '  [dry-run] %2d. %s\n' "$i" "$s"; i=$((i + 1)); done
  echo '  [dry-run] Limpieza: DELETE /api/v1/groups/{gid} y aws cognito-idp admin-delete-user'
  exit 0
fi

for t in aws curl; do command -v "$t" >/dev/null || { echo "No se encontró '$t'." >&2; exit 1; }; done

json_get() { # json_get KEY < JSON (primer valor de texto o número)
  grep -o "\"$1\":\(\"[^\"]*\"\|[-0-9.]*\|null\)" | head -n1 | sed -e "s/^\"$1\"://" -e 's/^"//' -e 's/"$//' || true
}
output() { aws cloudformation describe-stacks --stack-name "$STACK" --region "$REGION" \
  --query "Stacks[0].Outputs[?OutputKey=='$1'].OutputValue" --output text; }

TMP="$(mktemp -d)"
BODY="$TMP/body"; HDRS="$TMP/headers"
# http METHOD URL [JSON] [TOKEN] [extra curl args...] -> imprime el código HTTP; cuerpo en $BODY
http() {
  local method="$1" url="$2" data="${3:-}" tok="${4:-}"; shift 4 || shift $#
  local args=(-sS -o "$BODY" -D "$HDRS" -w '%{http_code}' -X "$method" --max-time 30)
  [[ -n "$tok" ]] && args+=(-H "Authorization: Bearer $tok")
  [[ -n "$data" ]] && args+=(-H 'Content-Type: application/json; charset=utf-8' --data-binary "$data")
  curl "${args[@]}" "$@" "$url" || echo 000
}

RESULTS=(); FAILED=0
record() { RESULTS+=("$1|$2|$3"); [[ "$2" == OK ]] || FAILED=1; }
check() { # check NAME EXPECTED ACTUAL [DETAIL]
  if [[ "$3" == "$2" ]]; then record "$1" OK "HTTP $3 ${4:-}"
  else record "$1" FALLO "HTTP $3, se esperaba $2. $(head -c 160 "$BODY" 2>/dev/null | tr '\n' ' ')"; fi
}

API_URL="$(output ApiUrl)"; POOL_ID="$(output UserPoolId)"; SPA_CLIENT="$(output UserPoolClientId)"
SMOKE_CLIENT="$(output SmokeClientId)"; FRONT="$(output FrontendUrl)"
for v in API_URL POOL_ID SPA_CLIENT SMOKE_CLIENT FRONT; do
  if [[ -z "${!v}" || "${!v}" == None ]]; then echo "Falta una salida del stack ($v)." >&2; rm -rf "$TMP"; exit 1; fi
done
API="${API_URL%/}/api/v1"; FRONT="${FRONT%/}"

# Contraseña aleatoria local (no se imprime).
PASSWORD="Aa1!$(head -c 24 /dev/urandom | base64 | tr '+/=' 'xxx' | tr -d '\n')"
USER_CREATED=0; GID=""; TOKEN=""

cleanup() {
  local rc=$?
  set +e
  echo; echo 'Limpieza...'
  if [[ -n "$GID" && -n "$TOKEN" ]]; then
    echo "  DELETE grupo: HTTP $(curl -sS -o /dev/null -w '%{http_code}' -X DELETE -H "Authorization: Bearer $TOKEN" "$API/groups/$GID")"
  fi
  if (( USER_CREATED )); then
    if aws cognito-idp admin-delete-user --user-pool-id "$POOL_ID" --username "$USER_NAME" --region "$REGION"; then
      echo "  Usuario $USER_NAME borrado"
    else echo "  No se pudo borrar el usuario $USER_NAME"; FAILED=1; fi
  fi
  PASSWORD=""; rm -rf "$TMP"
  echo
  printf '%-32s %-7s %s\n' PASO RESULTADO DETALLE
  for r in "${RESULTS[@]}"; do IFS='|' read -r n s d <<<"$r"; printf '%-32s %-7s %s\n' "$n" "$s" "$d"; done
  if (( FAILED )) || (( rc != 0 )); then echo 'PRUEBA DE HUMO: FALLÓ'; exit 1; fi
  echo 'PRUEBA DE HUMO: OK'; exit 0
}
trap cleanup EXIT

aws cognito-idp admin-create-user --user-pool-id "$POOL_ID" --username "$USER_NAME" --message-action SUPPRESS \
  --user-attributes "Name=email,Value=$USER_NAME" Name=email_verified,Value=true --region "$REGION" >/dev/null
USER_CREATED=1
aws cognito-idp admin-set-user-password --user-pool-id "$POOL_ID" --username "$USER_NAME" \
  --password "$PASSWORD" --permanent --region "$REGION" >/dev/null
TOKEN="$(aws cognito-idp admin-initiate-auth --user-pool-id "$POOL_ID" --client-id "$SMOKE_CLIENT" \
  --auth-flow ADMIN_USER_PASSWORD_AUTH --auth-parameters "USERNAME=$USER_NAME,PASSWORD=$PASSWORD" \
  --region "$REGION" --query AuthenticationResult.IdToken --output text)"
[[ -n "$TOKEN" && "$TOKEN" != None ]] || { record 'Preparación' FALLO 'Cognito no devolvió IdToken'; exit 1; }
echo "Usuario temporal: $USER_NAME (token obtenido)"

# 1. Frontend
code="$(http GET "$FRONT/" '' '')"
if [[ "$code" == 200 ]] && grep -qi '<html' "$BODY"; then record "${STEPS[0]}" OK 'HTTP 200, HTML'
else record "${STEPS[0]}" FALLO "HTTP $code (se esperaba 200 con HTML)"; fi
# 2. Grupo
code="$(http POST "$API/groups" "{\"name\":\"Smoke $STAMP\",\"subject\":\"Smoke test\",\"period\":\"2026-1\"}" "$TOKEN")"
[[ "$code" == 201 ]] && GID="$(json_get id <"$BODY")"
check "${STEPS[1]}" 201 "$code" "gid=$GID"
# 3. Alumno
MATRICULA="S${STAMP:4}"
code="$(http POST "$API/groups/$GID/students" "{\"matricula\":\"$MATRICULA\",\"name\":\"Alumno Smoke\",\"email\":\"alumno-$STAMP@example.com\"}" "$TOKEN")"
check "${STEPS[2]}" 201 "$code"
# 4. Sesión
SID=""
code="$(http POST "$API/groups/$GID/sessions" '{"durationMinutes":2,"lateThresholdMinutes":1}' "$TOKEN")"
[[ "$code" == 201 ]] && SID="$(json_get id <"$BODY")"
check "${STEPS[3]}" 201 "$code" "sid=$SID"
# 5. QR
QR=""
code="$(http GET "$API/groups/$GID/sessions/$SID/qr" '' "$TOKEN")"
[[ "$code" == 200 ]] && QR="$(json_get token <"$BODY")"
check "${STEPS[4]}" 200 "$code"
# 6-8. Público
code="$(http GET "$API/public/sessions" '' '' -G --data-urlencode "token=$QR")"
check "${STEPS[5]}" 200 "$code"
ATT="{\"token\":\"$QR\",\"matricula\":\"$MATRICULA\",\"deviceId\":\"smoke-$STAMP-$RANDOM$RANDOM\"}"
check "${STEPS[6]}" 201 "$(http POST "$API/public/attendance" "$ATT" '')"
check "${STEPS[7]}" 409 "$(http POST "$API/public/attendance" "$ATT" '')"
# 9. Dashboard
check "${STEPS[8]}" 200 "$(http GET "$API/groups/$GID/dashboard" '' "$TOKEN")"
# 10-11. Reporte
REPORT_URL=""
code="$(http POST "$API/groups/$GID/reports" '{"format":"XLSX"}' "$TOKEN")"
[[ "$code" == 201 ]] && REPORT_URL="$(json_get url <"$BODY")"
check "${STEPS[9]}" 201 "$code"
if [[ -n "$REPORT_URL" ]]; then check "${STEPS[10]}" 200 "$(http GET "$REPORT_URL" '' '')"
else record "${STEPS[10]}" FALLO 'Sin URL de reporte'; fi
# 12. Sin token
check "${STEPS[11]}" 401 "$(http GET "$API/groups" '' '')"
# 13. Preflight CORS
code="$(http OPTIONS "$API/groups" '' '' -H "Origin: $FRONT" -H 'Access-Control-Request-Method: GET' -H 'Access-Control-Request-Headers: authorization')"
allow="$(grep -i '^access-control-allow-origin:' "$HDRS" | head -n1 | cut -d' ' -f2- | tr -d '\r')"
if [[ ( "$code" == 200 || "$code" == 204 ) && ( "$allow" == "$FRONT" || "$allow" == '*' ) ]]; then
  record "${STEPS[12]}" OK "HTTP $code, origin permitido"
else record "${STEPS[12]}" FALLO "HTTP $code, Access-Control-Allow-Origin='$allow'"; fi
# 14. Health público
code="$(http GET "$API/public/health" '' '')"
if [[ "$code" == 200 ]] && grep -Eq '"status" *: *"ok"' "$BODY"; then record "${STEPS[13]}" OK 'HTTP 200, status ok'
else check "${STEPS[13]}" 200 "$code" 'sin status ok'; fi
