# ADR 0002: DynamoDB con diseño single-table

- Estado: Aceptado
- Fecha: 2026-12-29

## Contexto

Las entidades son profesor, grupo, alumno, inscripción, sesión de clase, registro de asistencia y contadores de rate limit. Los patrones de acceso son conocidos de antemano (ver `design.md`, tabla de patrones AP1 a AP14). Varias escrituras deben ser atómicas entre entidades: grupo + candado de nombre, sesión + candado de sesión abierta, alumno + inscripción.

## Decisión

Usar una sola tabla `asistenciaqr-{env}` con claves genéricas `PK`/`SK`, dos índices globales (`GSI1` por alumno, `GSI2` por grupo y fecha) y TTL en `expiresAt`. El acceso se hace con DynamoDB Enhanced Client y una clase `Keys` que centraliza los prefijos (`TEACHER#`, `GROUP#`, `SESSION#`, `STUDENT#`).

## Consecuencias

- Cada pantalla se resuelve con una o dos llamadas; las transacciones entre tipos de entidad son posibles porque comparten tabla.
- Un solo recurso en SAM y una sola política IAM.
- El modelo es menos legible que uno relacional; se compensa con la documentación de patrones de acceso y pruebas de integración contra DynamoDB Local.
- Agregar un patrón de acceso nuevo puede requerir un índice nuevo o duplicar atributos.
- Los registros de asistencia duplican `GSI2PK`/`GSI2SK` para evitar N consultas en el dashboard.

## Alternativas

- **Una tabla por entidad:** más fácil de leer, pero el dashboard necesitaría varias consultas encadenadas y las transacciones abarcarían varias tablas y varios permisos.
- **Base relacional (Aurora Serverless o RDS):** encaja con SQL Server que ya domino, pero tiene costo mínimo mensual y no es parte del stack solicitado.
