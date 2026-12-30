# ADR 0009: Desarrollo local con DynamoDB Local y S3Mock

- Estado: Aceptado
- Fecha: 2026-12-29

## Contexto

Todo el sistema debe ejecutarse en local con Docker Compose, sin cuenta de AWS ni costos.

## Decisión

`docker-compose.yml` levanta `amazon/dynamodb-local`, `adobe/s3mock`, un contenedor de inicialización que crea la tabla y el bucket, y el backend con el perfil `local`. En ese perfil los clientes del SDK apuntan a los endpoints locales, la clave HMAC se lee de una variable de entorno de desarrollo y la autenticación se simula con la cabecera `X-Debug-User` (ADR 0005). El frontend corre con `npm run dev` en `http://localhost:5173` contra el backend local. Las pruebas de integración usan las mismas imágenes con Testcontainers.

## Consecuencias

- Imágenes ligeras con licencias abiertas, sin registro ni token.
- Cognito no se emula; la autenticación real solo se prueba en `dev` en AWS.
- El comportamiento de DynamoDB Local puede diferir en detalles de límites y rendimiento, no en la semántica de escrituras condicionales.

## Alternativas

- **LocalStack:** emula más servicios, incluido Cognito en planes de pago, pero es más pesado y requiere cuenta para varias funciones.
- **MinIO:** compatible con S3, pero más pesado que S3Mock para pruebas.
