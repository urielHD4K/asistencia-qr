[![backend](https://github.com/urielHD4K/asistencia-qr/actions/workflows/backend.yml/badge.svg)](https://github.com/urielHD4K/asistencia-qr/actions/workflows/backend.yml) [![frontend](https://github.com/urielHD4K/asistencia-qr/actions/workflows/frontend.yml/badge.svg)](https://github.com/urielHD4K/asistencia-qr/actions/workflows/frontend.yml) [![security](https://github.com/urielHD4K/asistencia-qr/actions/workflows/security.yml/badge.svg)](https://github.com/urielHD4K/asistencia-qr/actions/workflows/security.yml)
# asistencia-qr
Sistema serverless de control de asistencia con códigos QR. Java 21, AWS Lambda, DynamoDB, Cognito y SAM.

## Desarrollo local

`docker compose up -d --build` levanta DynamoDB Local (8000), S3Mock (9090) y el backend (8080, perfil `local`). Variables relevantes:

- `APP_S3_ENDPOINT`: endpoint de S3 que usa el backend (dentro de compose, `http://s3mock:9090`).
- `APP_S3_PUBLIC_ENDPOINT`: endpoint con el que se firman las URL prefirmadas. Debe ser accesible desde el navegador/host (`http://localhost:9090`), porque `s3mock` solo resuelve dentro de la red de compose. Vacío usa `APP_S3_ENDPOINT`; en AWS se deja vacío.
