#!/usr/bin/env bash
# Carga datos de ejemplo en el entorno local (docker compose up). Equivalente a seed-local.ps1.
#
#   1. Crea dos grupos.
#   2. Inscribe alumnos desde scripts/data/students-sample.csv con la URL prefirmada de S3Mock.
#   3. Con HISTORY=1 (por defecto), escribe sesiones cerradas en fechas pasadas directamente en
#      DynamoDB Local (ClassSession + AttendanceRecord con GSI1/GSI2) y retrasa enrolledAt de las
#      inscripciones para que esas sesiones cuenten. La API no permite registrar en el pasado.
#   4. Inicia una sesión real por grupo, registra alumnos por el endpoint público, corrige uno a
#      JUSTIFICADO y cierra la sesión.
# Si los grupos de ejemplo ya existen, no escribe nada y solo muestra el resumen.
#
# Uso: ./scripts/seed-local.sh            (HISTORY=0 ./scripts/seed-local.sh para omitir historial)
# Requiere: bash, curl, date de GNU coreutils; AWS CLI o Docker para el historial.
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
TEACHER="${TEACHER:-teacher-demo}"
DYNAMO_ENDPOINT="${DYNAMO_ENDPOINT:-http://localhost:8000}"
TABLE="${TABLE:-asistenciaqr-local}"
HISTORY="${HISTORY:-1}"
HISTORY_WEEKS="${HISTORY_WEEKS:-6}"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(dirname "$SCRIPT_DIR")"
CSV="$SCRIPT_DIR/data/students-sample.csv"

GROUP_NAMES=("Redes de Computadoras" "Programación Web")
GROUP_SUBJECTS=("Redes I" "Desarrollo Web")
GROUP_SIZES=(25 15)
PERIOD="2026-1"

api() { # api METHOD PATH [JSON]
  local args=(-sS -f -X "$1" -H "X-Debug-User: $TEACHER" "$BASE_URL$2")
  if [[ $# -ge 3 ]]; then
    # El cuerpo va por stdin: en Windows los argumentos de curl pierden los caracteres UTF-8.
    args+=(-H 'Content-Type: application/json; charset=utf-8' --data-binary @-)
    printf '%s' "$3" | curl "${args[@]}"
  else
    curl "${args[@]}"
  fi
}

# Extrae el primer valor de texto o número de una clave en un JSON plano.
json_get() {
  grep -o "\"$1\":\(\"[^\"]*\"\|[-0-9.]*\|null\)" | head -n1 | sed -e "s/^\"$1\"://" -e 's/^"//' -e 's/"$//'
}

wait_backend() {
  for _ in $(seq 1 60); do
    if api GET /api/v1/groups >/dev/null 2>&1; then return 0; fi
    sleep 2
  done
  echo "El backend no responde en $BASE_URL. Ejecuta 'docker compose up -d --build' primero." >&2
  exit 1
}

iso() { date -u -d "@$1" +%Y-%m-%dT%H:%M:%SZ; }

# Estado determinista por alumno y sesión; vacío = sin registro (AUSENTE derivado).
seed_status() {
  local st=$1 s=$2
  if { [[ $st -eq 4 ]] || [[ $st -eq 11 ]]; } && (( s % 2 == 0 )); then echo ""; return; fi
  case $(( (st * 7 + s * 3) % 10 )) in
    0) echo "" ;;
    1) echo "LATE" ;;
    2) if (( s % 3 == 0 )); then echo "EXCUSED"; else echo "PRESENT"; fi ;;
    *) echo "PRESENT" ;;
  esac
}

json_escape() { sed -e 's/\\/\\\\/g' -e 's/"/\\"/g' <<<"$1"; }

# Escribe un ítem (JSON de DynamoDB) por línea en $ITEMS_FILE.
history_items() { # gid groupName groupIndex count
  local gid=$1 gname; gname=$(json_escape "$2"); local gi=$3 count=$4
  local today first enrolled
  today=$(date -u +%s); today=$(( today - today % 86400 ))
  first=$(( today - 7 * 86400 * HISTORY_WEEKS + 15 * 3600 ))
  enrolled=$(iso $(( first - 86400 )))
  local -a mats=()
  while IFS=, read -r m n e; do
    mats+=("$m")
    n=$(json_escape "$n")
    printf '{"PK":{"S":"GROUP#%s"},"SK":{"S":"STUDENT#%s"},"GSI1PK":{"S":"STUDENT#%s"},"GSI1SK":{"S":"GROUP#%s"},"gid":{"S":"%s"},"matricula":{"S":"%s"},"name":{"S":"%s"},"email":{"S":"%s"},"enrolledAt":{"S":"%s"}}\n' \
      "$gid" "$m" "$m" "$gid" "$gid" "$m" "$n" "$e" "$enrolled" >>"$ITEMS_FILE"
  done < <(tail -n +2 "$CSV" | head -n "$count" | tr -d '\r')
  local s i start start_iso sid status m offset recorded manual updated
  for (( s = 0; s < HISTORY_WEEKS; s++ )); do
    start=$(( first + 7 * 86400 * s )); start_iso=$(iso "$start")
    sid=$(printf '01JSEEDG%dS%02d' "$gi" "$s"); sid="${sid}$(printf '0%.0s' $(seq 1 $(( 26 - ${#sid} ))))"
    printf '{"PK":{"S":"GROUP#%s"},"SK":{"S":"SESSION#%s#%s"},"sid":{"S":"%s"},"gid":{"S":"%s"},"groupName":{"S":"%s"},"startedAt":{"S":"%s"},"durationMin":{"N":"10"},"lateMin":{"N":"5"},"closedAt":{"S":"%s"},"blockedAttempts":{"N":"%d"}}\n' \
      "$gid" "$start_iso" "$sid" "$sid" "$gid" "$gname" "$start_iso" "$(iso $(( start + 600 )))" $(( s % 3 )) >>"$ITEMS_FILE"
    for (( i = 0; i < ${#mats[@]}; i++ )); do
      status=$(seed_status "$i" "$s")
      [[ -z $status ]] && continue
      m=${mats[$i]}
      if [[ $status == LATE ]]; then offset=360; else offset=$(( 30 + i * 5 )); fi
      recorded=$(iso $(( start + offset ))); manual=false; updated=$recorded
      if [[ $status == EXCUSED ]]; then manual=true; updated=$(iso $(( start + 86400 ))); fi
      printf '{"PK":{"S":"SESSION#%s"},"SK":{"S":"STUDENT#%s"},"GSI1PK":{"S":"STUDENT#%s"},"GSI1SK":{"S":"ATT#%s"},"GSI2PK":{"S":"GROUP#%s"},"GSI2SK":{"S":"%s#%s#%s"},"sid":{"S":"%s"},"gid":{"S":"%s"},"matricula":{"S":"%s"},"sessionStartedAt":{"S":"%s"},"status":{"S":"%s"},"recordedAt":{"S":"%s"},"manual":{"BOOL":%s},"updatedAt":{"S":"%s"}}\n' \
        "$sid" "$m" "$m" "$sid" "$gid" "$start_iso" "$sid" "$m" "$sid" "$gid" "$m" "$start_iso" "$status" "$recorded" "$manual" "$updated" >>"$ITEMS_FILE"
    done
  done
}

write_items() { # dir con ITEMS_FILE -> lotes de 25 y batch-write-item
  local dir=$1 n=0
  split -l 25 -d -a 3 "$ITEMS_FILE" "$dir/chunk-"
  for chunk in "$dir"/chunk-*; do
    { printf '{"%s":[' "$TABLE"; sed -e 's/^/{"PutRequest":{"Item":/' -e 's/$/}},/' "$chunk" | sed '$ s/,$//'; printf ']}'; } \
      >"$dir/batch-$(printf %03d $n).json"
    rm "$chunk"; n=$(( n + 1 ))
  done
  rm "$ITEMS_FILE"
  if command -v aws >/dev/null 2>&1; then
    for f in "$dir"/batch-*.json; do
      AWS_ACCESS_KEY_ID=local AWS_SECRET_ACCESS_KEY=local AWS_DEFAULT_REGION=us-east-1 \
        aws dynamodb batch-write-item --endpoint-url "$DYNAMO_ENDPOINT" --request-items "file://$f" >/dev/null
    done
  else
    # Sin AWS CLI: usa la imagen aws-cli del servicio init dentro de la red de compose.
    # En Git Bash, Docker necesita la ruta de Windows y que MSYS no reescriba /seed.
    local host_dir; host_dir=$(cygpath -w "$dir" 2>/dev/null || echo "$dir")
    (cd "$ROOT" && MSYS_NO_PATHCONV=1 docker compose run --rm --no-deps -T -v "$host_dir:/seed:ro" --entrypoint sh init -c \
      'set -e; for f in /seed/*.json; do aws dynamodb batch-write-item --endpoint-url http://dynamodb-local:8000 --request-items file://$f >/dev/null; done' >/dev/null 2>"$dir/docker.log") \
      || { cat "$dir/docker.log" >&2; echo "docker compose run init falló al escribir en DynamoDB Local" >&2; return 1; }
  fi
  echo "$n"
}

uuid() { # UUID v4 (Linux, macOS o Git Bash sin uuidgen)
  if [[ -r /proc/sys/kernel/random/uuid ]]; then cat /proc/sys/kernel/random/uuid; return; fi
  if command -v uuidgen >/dev/null 2>&1; then uuidgen | tr 'A-Z' 'a-z'; return; fi
  local h; h=$(od -An -N16 -tx1 /dev/urandom | tr -d ' \n')
  printf '%s-%s-4%s-%x%s-%s\n' "${h:0:8}" "${h:8:4}" "${h:13:3}" $(( 8 + 0x${h:16:1} % 4 )) "${h:17:3}" "${h:20:12}"
}

live_session() { # gid count
  local gid=$1 count=$2 session sid token registered=0 i m
  session=$(api POST "/api/v1/groups/$gid/sessions" '{"durationMinutes":5,"lateThresholdMinutes":3}')
  sid=$(json_get id <<<"$session")
  token=$(api GET "/api/v1/groups/$gid/sessions/$sid/qr" | json_get token)
  i=0
  while IFS=, read -r m _ _; do
    if (( i % 5 != 4 )); then
      curl -sS -f -X POST "$BASE_URL/api/v1/public/attendance" -H 'Content-Type: application/json' \
        --data-binary "{\"token\":\"$token\",\"matricula\":\"$m\",\"deviceId\":\"$(uuid)\"}" >/dev/null || return 1
      registered=$(( registered + 1 ))
    fi
    i=$(( i + 1 ))
  done < <(tail -n +2 "$CSV" | head -n "$count" | tr -d '\r')
  m=$(tail -n +2 "$CSV" | sed -n 5p | cut -d, -f1)
  api PUT "/api/v1/groups/$gid/sessions/$sid/attendance/$m" '{"status":"JUSTIFICADO"}' >/dev/null
  api POST "/api/v1/groups/$gid/sessions/$sid/close" >/dev/null
  echo "$registered"
}

summary() { # gids...
  echo
  echo "Resumen:"
  local gid d
  for gid in "$@"; do
    d=$(api GET "/api/v1/groups/$gid/dashboard")
    echo "  $gid: $(grep -o '"matricula"' <<<"$d" | wc -l | tr -d ' ') alumnos, $(json_get closedSessions <<<"$d") sesiones cerradas, asistencia $(json_get groupPercentage <<<"$d") %"
  done
  echo
  echo "Ver el dashboard:"
  for gid in "$@"; do
    echo "  curl -H 'X-Debug-User: $TEACHER' $BASE_URL/api/v1/groups/$gid/dashboard"
  done
  echo "  Frontend: http://localhost:5173/groups (perfil local, usuario $TEACHER)"
}

wait_backend
existing=$(api GET /api/v1/groups)
if grep -q "\"name\":\"${GROUP_NAMES[0]}\"" <<<"$existing"; then
  echo "Ya existen datos de ejemplo para $TEACHER; no se escribe nada."
  echo "Para recargarlos: docker compose down && docker compose up -d --build && ./scripts/seed-local.sh"
  mapfile -t ids < <(grep -o '"id":"[^"]*"' <<<"$existing" | sed -e 's/"id":"//' -e 's/"$//')
  summary "${ids[@]}"
  exit 0
fi

created=()
for g in 0 1; do
  body=$(printf '{"name":"%s","subject":"%s","period":"%s"}' "${GROUP_NAMES[$g]}" "${GROUP_SUBJECTS[$g]}" "$PERIOD")
  gid=$(api POST /api/v1/groups "$body" | json_get id)
  count=${GROUP_SIZES[$g]}
  ticket=$(api POST "/api/v1/groups/$gid/imports")
  upload_url=$(json_get uploadUrl <<<"$ticket" | sed 's/\\u0026/\&/g')
  upload_id=$(json_get uploadId <<<"$ticket")
  head -n $(( count + 1 )) "$CSV" | curl -sS -f -X PUT -H 'Content-Type: text/csv' --data-binary @- "$upload_url" >/dev/null
  result=$(api POST "/api/v1/groups/$gid/imports/$upload_id/process")
  echo "Grupo '${GROUP_NAMES[$g]}' creado; CSV: $(json_get enrolled <<<"$result") inscritos, $(json_get rejected <<<"$result") rechazados"
  if [[ $HISTORY == 1 ]]; then
    tmp=$(mktemp -d)
    ITEMS_FILE="$tmp/items.jsonl"
    history_items "$gid" "${GROUP_NAMES[$g]}" $(( g + 1 )) "$count"
    items=$(wc -l <"$ITEMS_FILE" | tr -d ' ')
    batches=$(write_items "$tmp")
    rm -rf "$tmp"
    echo "  Historial: $HISTORY_WEEKS sesiones escritas en DynamoDB Local ($items ítems, $batches lotes)"
  fi
  registered=$(live_session "$gid" "$count")
  echo "  Sesión en vivo: $registered registros por la API, 1 corrección a JUSTIFICADO, cerrada"
  created+=("$gid")
done
summary "${created[@]}"
