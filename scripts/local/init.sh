#!/bin/sh
# Crea la tabla y el bucket locales. Idempotente.
set -eu

TABLE=asistenciaqr-local
BUCKET=asistenciaqr-local-files
DDB=http://dynamodb-local:8000
S3=http://s3mock:9090

if aws dynamodb describe-table --endpoint-url "$DDB" --table-name "$TABLE" >/dev/null 2>&1; then
  echo "Tabla $TABLE ya existe"
else
  aws dynamodb create-table --endpoint-url "$DDB" --cli-input-json file:///scripts/create-table.json >/dev/null
  aws dynamodb wait table-exists --endpoint-url "$DDB" --table-name "$TABLE"
  echo "Tabla $TABLE creada"
fi

aws dynamodb update-time-to-live --endpoint-url "$DDB" --table-name "$TABLE" \
  --time-to-live-specification "Enabled=true,AttributeName=expiresAt" >/dev/null 2>&1 \
  || echo "TTL ya configurado en $TABLE"

if aws s3api head-bucket --endpoint-url "$S3" --bucket "$BUCKET" >/dev/null 2>&1; then
  echo "Bucket $BUCKET ya existe"
else
  aws s3api create-bucket --endpoint-url "$S3" --bucket "$BUCKET" >/dev/null
  echo "Bucket $BUCKET creado"
fi
