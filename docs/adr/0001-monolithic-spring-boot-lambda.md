# ADR 0001: Lambda monolítica con Spring Boot y SnapStart

- Estado: Aceptado
- Fecha: 2026-12-29

## Contexto

El backend debe usar Java 21 y Spring Boot 3 sobre AWS Lambda. Spring Boot arranca en varios segundos, lo que en Lambda se traduce en arranques en frío lentos. Hay unos 20 endpoints.

## Decisión

Empaquetar toda la API como una sola función Lambda con `aws-serverless-java-container-springboot3`, arquitectura arm64, 1024 MB y SnapStart activado sobre una versión publicada (alias `live`). API Gateway HTTP API envía todas las rutas `/api/v1/{proxy+}` a esa función. La clave HMAC se lee de Parameter Store durante la inicialización, antes del snapshot.

## Consecuencias

- Un solo artefacto, un solo pipeline y el mismo código corre como Spring Boot normal en local.
- SnapStart reduce el arranque en frío a menos de 1 a 2 s; en Java no tiene costo adicional.
- Hay que evitar estado único por instancia creado antes del snapshot (por ejemplo, semillas aleatorias); se documenta y se usan hooks de CRaC si hace falta.
- Todas las rutas comparten permisos IAM. Se acepta porque todas usan la misma tabla y bucket.

## Alternativas

- **Una Lambda por endpoint:** permisos más finos, pero 20 arranques en frío distintos, más plantilla y más complejidad sin beneficio a esta escala.
- **Contenedor en ECS Fargate o App Runner:** sin arranque en frío, pero con costo fijo mensual incompatible con la meta de $0.
