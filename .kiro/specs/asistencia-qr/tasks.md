# Implementation Plan: AsistenciaQR

## Overview

El plan avanza de adentro hacia afuera: primero el esqueleto del backend y el entorno local, después las utilidades puras con sus pruebas de propiedades, luego cada módulo de negocio (grupos, alumnos, CSV, sesiones, asistencia, dashboard, reportes), el frontend, y al final la infraestructura en AWS, el despliegue, el CI y el README. Todo el código, nombres y commits van en inglés (Conventional Commits); la documentación, en español. Las tareas marcadas con `*` son opcionales (pruebas de propiedades y algunas pruebas de UI y carga) y se pueden omitir para un MVP más rápido, aunque las pruebas de propiedades ayudan a alcanzar el 80 % de cobertura en `service` y `util`.

## Tasks

- [x] 1. Preparar el esqueleto del backend y el entorno local
  - [x] 1.1 Crear el proyecto Maven del backend
    - `backend/pom.xml` con Java 21, Spring Boot 3, `aws-serverless-java-container-springboot3`, AWS SDK v2 (DynamoDB Enhanced, S3, SSM), MapStruct, Jakarta Validation, `logstash-logback-encoder`, ZXing, Apache Commons CSV, OpenPDF, Apache POI
    - Dependencias de prueba: JUnit 5, Mockito, AssertJ, jqwik, ArchUnit, Testcontainers
    - Plugins: Spotless (google-java-format), Checkstyle, JaCoCo con regla de 80 % de líneas en `service` y `util`, Maven Shade para el artefacto de Lambda
    - Crear los paquetes `config`, `controller`, `service`, `repository`, `mapper`, `domain`, `dto`, `exception`, `util` en `main` y `test`
    - _Requirements: 16.2, 16.3, 16.4_
  - [x] 1.2 Crear `docker-compose.yml` para desarrollo local
    - Servicios `dynamodb-local`, `s3mock`, contenedor `init` que crea la tabla con `GSI1`, `GSI2` y TTL, y el bucket; servicio `backend` con perfil `local`
    - `scripts/local/create-table.json` con la definición de la tabla
    - _Requirements: 16.1_
  - [x] 1.3 Implementar el paquete `config`
    - `DynamoDbConfig`, `S3Config` con endpoint configurable por perfil; `ClockConfig`; `CorsConfig` con orígenes por propiedad (`http://localhost:5173` en `local`)
    - `LoggingConfig`: filtro MDC con `requestId` y `path`; `logback-spring.xml` con salida JSON
    - `SecurityConfig`: resolver de `teacherId` desde el contexto de API Gateway y, solo en perfil `local`, desde `X-Debug-User`; responde 401 si falta
    - `StreamLambdaHandler` de `aws-serverless-java-container`
    - _Requirements: 1.6, 12.3, 15.1, 16.1_
  - [x] 1.4 Escribir pruebas de arquitectura con ArchUnit
    - Controllers solo dependen de services y dtos; solo `repository` importa `software.amazon.awssdk.services.dynamodb`; `service` no importa `org.springframework.http` ni `jakarta.servlet`
    - _Requirements: 16.2_

- [x] 2. Implementar el manejo de errores
  - [x] 2.1 Crear `ApiError`, excepciones propias y `GlobalExceptionHandler`
    - `ResourceNotFoundException`, `ConflictException`, `DeviceAlreadyUsedException`, `QrTokenExpiredException`, `InvalidCsvException`, `RateLimitExceededException`
    - Mapeo a 400/401/404/409/410/429/500 con los códigos del diseño, `fieldErrors` para validación y mensaje genérico en 500
    - Log nivel ERROR con `requestId` y tipo de excepción en 5xx
    - _Requirements: 10.1, 10.2, 10.3, 15.2_
  - [x] 2.2 Escribir pruebas `@WebMvcTest` del manejador de errores
    - Un controller de prueba que lanza cada excepción; verificar estado, `code`, `fieldErrors` y ausencia de trazas en 500
    - _Requirements: 10.2, 10.3, 15.2_

- [x] 3. Implementar las utilidades puras
  - [x] 3.1 Implementar `InputValidators` y anotaciones Jakarta personalizadas
    - `@Matricula`, `@Period`, `@DeviceId`; normalización de matrícula a mayúsculas
    - _Requirements: 2.1, 3.1, 6.12, 10.1_
  - [ ]* 3.2 Escribir prueba de propiedad de los validadores de entrada
    - **Property 5: Validadores de entrada**
    - **Validates: Requirements 2.1, 3.1, 10.1**
  - [x] 3.3 Implementar `QrTokenSigner` y `QrSigningKeyConfig`
    - Formato `base64url(json).base64url(hmac)`, comparación en tiempo constante, vigencia de 30 s con `Clock` inyectado
    - Clave desde SSM al iniciar; en perfil `local`, desde variable de entorno
    - _Requirements: 5.5, 6.5, 12.2_
  - [ ]* 3.4 Escribir prueba de propiedad del round trip del Token_QR
    - **Property 1: Round trip del Token_QR**
    - **Validates: Requirements 5.5, 6.2**
  - [ ]* 3.5 Escribir prueba de propiedad de integridad y expiración del Token_QR
    - **Property 2: Integridad y expiración del Token_QR**
    - **Validates: Requirements 5.5, 6.5**
  - [x] 3.6 Implementar `AttendanceClassifier` y la validación de parámetros de sesión
    - `classify(startedAt, lateThreshold, duration, registeredAt)`; validador de clase `@ValidSessionParams` (1 ≤ d ≤ 30, 0 ≤ t < d) con valores por defecto 5 y 3
    - _Requirements: 5.2, 5.3, 5.7, 6.2, 6.3_
  - [ ]* 3.7 Escribir prueba de propiedad de la clasificación por tiempo
    - **Property 3: Clasificación de asistencia por tiempo transcurrido**
    - **Validates: Requirements 5.7, 6.2, 6.3, 6.5**
  - [ ]* 3.8 Escribir prueba de propiedad de los parámetros de sesión
    - **Property 4: Validación de parámetros de sesión**
    - **Validates: Requirements 5.3**
  - [x] 3.9 Implementar `SensitiveDataMasker` como conversor de Logback
    - Enmascara correos, Token_QR, UUID de dispositivo y matrículas (conserva los dos últimos caracteres)
    - _Requirements: 11.3_
  - [ ]* 3.10 Escribir prueba de propiedad del enmascaramiento
    - **Property 17: Enmascaramiento de datos sensibles**
    - **Validates: Requirements 11.3**

- [x] 4. Checkpoint: utilidades base
  - Ejecutar `mvn verify`; Spotless, Checkstyle, ArchUnit y las pruebas deben pasar. Preguntar al usuario si surge alguna duda.

- [x] 5. Implementar la gestión de grupos
  - [x] 5.1 Crear el dominio `Group`, la clase `Keys` y `GroupRepository`
    - Beans del Enhanced Client con `PK`/`SK`; Query AP1, GetItem AP2, TransactWrite AP3 con `GroupNameLock`, borrado en cascada AP14
    - Traducir `ConditionalCheckFailedException` y `TransactionCanceledException` a `ConflictException`
    - _Requirements: 2.1, 2.2, 2.4, 2.6_
  - [x] 5.2 Implementar `GroupService`, `GroupMapper` y los DTO de grupo
    - Crear, listar, obtener, actualizar (renombrar mueve el `GroupNameLock`), eliminar; grupo ajeno → `ResourceNotFoundException`
    - _Requirements: 2.1, 2.2, 2.3, 2.4, 2.5, 2.6_
  - [ ]* 5.3 Escribir prueba de propiedad del aislamiento entre profesores
    - **Property 14: Aislamiento entre profesores**
    - **Validates: Requirements 2.2, 2.5**
  - [x] 5.4 Implementar `GroupController` con pruebas `@WebMvcTest`
    - Rutas `/api/v1/groups/**`; validar 201, 200, 204, 400, 404, 409 y 401 sin usuario
    - _Requirements: 1.6, 2.1, 2.3, 2.4, 2.5, 2.6_
  - [x] 5.5 Escribir pruebas de integración de `GroupRepository` con Testcontainers
    - Duplicado nombre + periodo, cascada completa de inscripciones, sesiones y registros
    - _Requirements: 2.4, 2.6_

- [x] 6. Implementar la gestión de alumnos
  - [x] 6.1 Crear los dominios `Student` y `Enrollment` y sus repositorios
    - AP4, AP5 (TransactWrite con `attribute_not_exists`), AP12 por `GSI1`
    - _Requirements: 3.1, 3.2, 3.3, 3.6_
  - [x] 6.2 Implementar `StudentService`, `StudentMapper` y los DTO de alumno
    - Alta reutilizando alumno existente, baja conservando historial, lista ordenada con `Collator` español, anonimización de nombre y correo en todos los ítems del alumno
    - _Requirements: 3.1, 3.2, 3.3, 3.4, 3.5, 3.6, 11.2_
  - [ ]* 6.3 Escribir prueba de propiedad del orden de alumnos
    - **Property 15: Orden de alumnos**
    - **Validates: Requirements 3.4**
  - [x] 6.4 Implementar `StudentController` con pruebas `@WebMvcTest`
    - Rutas `/groups/{gid}/students/**` y `DELETE /students/{matricula}`
    - _Requirements: 3.1, 3.3, 3.5, 11.2_
  - [x] 6.5 Escribir pruebas de integración de baja y anonimización
    - La baja conserva registros; la anonimización alcanza perfil, inscripciones y registros; alumno en varios grupos
    - _Requirements: 3.5, 3.6, 11.2_

- [x] 7. Implementar la carga masiva por CSV
  - [x] 7.1 Implementar `CsvStudentParser`
    - Encabezado exacto, UTF-8, máximo 500 filas, rechazo por fila con número de línea y motivo, duplicados contra inscritos y dentro del archivo
    - _Requirements: 4.2, 4.3, 4.4, 4.5_
  - [ ]* 7.2 Escribir prueba de propiedad del round trip del CSV
    - **Property 6: Round trip del CSV**
    - **Validates: Requirements 4.2**
  - [ ]* 7.3 Escribir prueba de propiedad de la clasificación de filas
    - **Property 7: Clasificación de filas del CSV**
    - **Validates: Requirements 4.3, 4.4**
  - [ ]* 7.4 Escribir prueba de propiedad del rechazo completo del archivo
    - **Property 8: Rechazo completo del CSV**
    - **Validates: Requirements 4.5**
  - [x] 7.5 Implementar `FileStorageRepository` y `CsvImportService`
    - URL prefirmada PUT de 5 min con límite de 1 MB en `csv/{gid}/{uploadId}.csv`, ítem `CsvUpload` con TTL, procesamiento con BatchWrite (AP6) y borrado del objeto al terminar
    - _Requirements: 4.1, 4.2, 4.6_
  - [x] 7.6 Implementar `CsvImportController` con pruebas de integración en S3Mock
    - Flujo completo: pedir URL, subir, procesar, verificar resumen y borrado del archivo
    - _Requirements: 4.1, 4.3, 4.5, 4.6_

- [x] 8. Checkpoint: grupos, alumnos y CSV
  - Ejecutar `docker compose up` y `mvn verify`; probar los endpoints con `X-Debug-User`. Preguntar al usuario si surge alguna duda.

- [x] 9. Implementar sesiones de clase y QR
  - [x] 9.1 Crear el dominio `ClassSession` y `ClassSessionRepository`
    - AP7 con `OpenSessionLock` condicional, AP8 paginado de 20 con cursor base64, cierre manual con `closedAt`, `blockedAttempts`
    - _Requirements: 5.1, 5.4, 5.8, 7.4_
  - [x] 9.2 Implementar `ClassSessionService` y `QrImageGenerator`
    - Iniciar con valores por defecto, estado efectivo CERRADA por tiempo o manual, emitir Token_QR y PNG base64 con ZXing, número de asistentes y de intentos bloqueados, historial
    - _Requirements: 5.1, 5.2, 5.4, 5.5, 5.6, 5.7, 5.8, 7.4_
  - [x] 9.3 Implementar `ClassSessionController` con pruebas `@WebMvcTest`
    - Iniciar, cerrar, QR (409 si está cerrada), historial
    - _Requirements: 5.1, 5.3, 5.4, 5.8, 7.4_

- [x] 10. Implementar el registro y la corrección de asistencia
  - [x] 10.1 Crear el dominio `AttendanceRecord` y `AttendanceRepository`
    - TransactWrite de `AttendanceRecord` + `DeviceLock` (hash SHA-256 y TTL de fin de sesión + 1 día), lectura del `DeviceLock` para distinguir `CONFLICT` de `DEVICE_ALREADY_USED`, `ADD blockedAttempts`, Query AP10 y AP11 por `GSI2`
    - _Requirements: 6.7, 6.8, 6.13, 6.14, 11.4_
  - [x] 10.2 Implementar `RateLimitService` y `RateLimitRepository`
    - Contador por `sha256(ip)` y minuto con `ADD` y TTL de 2 min; más de 10 → `RateLimitExceededException`
    - _Requirements: 6.9_
  - [ ]* 10.3 Escribir prueba de propiedad del límite por IP
    - **Property 10: Límite de intentos por IP**
    - **Validates: Requirements 6.9**
  - [x] 10.4 Implementar `AttendanceService.register`
    - Orden: rate limit → verificar token → sesión abierta → inscripción → clasificar → escritura transaccional
    - _Requirements: 6.2, 6.3, 6.5, 6.6, 6.7, 6.13, 6.15_
  - [ ]* 10.5 Escribir prueba de propiedad del registro único por alumno
    - **Property 9: Registro único por alumno y sesión**
    - **Validates: Requirements 6.7**
  - [ ]* 10.6 Escribir prueba de propiedad de una matrícula por dispositivo
    - **Property 18: Una matrícula por dispositivo y sesión**
    - **Validates: Requirements 6.13, 6.15, 7.1**
  - [x] 10.7 Implementar `listBySession` y `correct` en `AttendanceService`
    - Derivar AUSENTE para inscritos sin registro (solo si se inscribieron antes de la sesión), corrección con `manual=true` y `updatedAt`
    - _Requirements: 5.9, 7.1, 7.2, 7.3_
  - [ ]* 10.8 Escribir prueba de propiedad de la derivación de ausencias
    - **Property 11: Derivación de ausencias**
    - **Validates: Requirements 5.9, 7.1**
  - [x] 10.9 Implementar `PublicAttendanceController` y `AttendanceController` con pruebas `@WebMvcTest`
    - `GET /public/sessions`, `POST /public/attendance` (400 sin `deviceId` válido, 404, 409, 410, 429), lista y corrección del profesor (400 con estado inválido)
    - _Requirements: 6.1, 6.5, 6.6, 6.7, 6.9, 6.12, 6.13, 7.1, 7.2, 7.3_
  - [x] 10.10 Escribir pruebas de integración de concurrencia con Testcontainers
    - 100 hilos con la misma matrícula → un registro; mismo dispositivo con matrículas distintas → un registro y contador correcto; TTL del `DeviceLock` configurado
    - _Requirements: 6.8, 6.14, 11.4, 14.1_

- [x] 11. Implementar el dashboard
  - [x] 11.1 Implementar `AttendanceCalculator.summarize`
    - Totales por estado, porcentaje por alumno y por grupo con un decimal, filtro por rango, nulos sin sesiones, solo sesiones posteriores a `enrolledAt`
    - _Requirements: 8.1, 8.2, 8.3, 8.4_
  - [ ]* 11.2 Escribir prueba de propiedad del cálculo de porcentajes
    - **Property 12: Cálculo de porcentajes**
    - **Validates: Requirements 8.1, 8.2**
  - [ ]* 11.3 Escribir prueba de propiedad del filtro por fechas
    - **Property 13: Invariancia del filtro por fechas**
    - **Validates: Requirements 8.3**
  - [x] 11.4 Implementar `DashboardService` y `DashboardController`
    - `GET /groups/{gid}/dashboard?from=&to=` con AP11; porcentaje por grupo en `GET /groups`; 400 si `from > to`
    - _Requirements: 8.1, 8.2, 8.3, 8.4, 8.8_

- [x] 12. Implementar los reportes
  - [x] 12.1 Implementar `XlsxReportWriter`
    - Hoja resumen con encabezado del grupo y una fila por alumno; hoja de detalle alumno × sesión
    - _Requirements: 9.2, 9.3_
  - [ ]* 12.2 Escribir prueba de propiedad del round trip del XLSX
    - **Property 16: Round trip del reporte XLSX**
    - **Validates: Requirements 9.2, 9.3**
  - [x] 12.3 Implementar `PdfReportWriter` con prueba de ejemplo
    - Verificar el contenido extrayendo el texto del PDF generado
    - _Requirements: 9.2_
  - [x] 12.4 Implementar `ReportService` y `ReportController`
    - Generar, subir a `reports/{teacherId}/{ulid}.{ext}`, URL prefirmada GET de 15 min; 400 por formato o rango inválido
    - _Requirements: 9.1, 9.4_

- [x] 13. Documentar la API
  - [x] 13.1 Escribir `docs/api/openapi.yaml`
    - OpenAPI 3.1 con todos los endpoints, esquemas, seguridad JWT, `ApiError` y ejemplos; validarlo con Redocly CLI
    - _Requirements: 10.4_

- [x] 14. Checkpoint: backend completo en local
  - `mvn verify` con cobertura ≥ 80 % en `service` y `util`; flujo completo con `curl` contra Docker Compose. Preguntar al usuario si surge alguna duda.

- [x] 15. Implementar el frontend
  - [x] 15.1 Crear el proyecto React + Vite + TypeScript
    - `frontend/` con React Router, TanStack Query, ESLint, Prettier; `apiClient.ts` que adjunta el JWT y traduce `ApiError`; variables `VITE_API_URL`, `VITE_COGNITO_*`, `VITE_AUTH_MODE=local|cognito`
    - _Requirements: 10.2, 12.3_
  - [x] 15.2 Implementar registro, verificación, inicio y cierre de sesión
    - Amplify Auth en modo `cognito`; en modo `local`, selector de usuario que envía `X-Debug-User`; mensaje genérico en credenciales incorrectas
    - _Requirements: 1.1, 1.3, 1.4, 1.5, 1.7_
  - [x] 15.3 Implementar grupos, alumnos y carga de CSV
    - Lista de grupos con porcentaje, formulario de grupo, lista y alta de alumnos, subida de CSV con URL prefirmada y tabla de filas rechazadas
    - _Requirements: 2.1, 2.2, 2.3, 2.4, 3.1, 3.4, 3.5, 4.1, 4.3, 8.8_
  - [x] 15.4 Implementar la pantalla de QR en vivo
    - QR a pantalla completa renovado cada 25 s, cuenta regresiva, asistentes, intentos bloqueados, botón de cierre
    - _Requirements: 5.1, 5.6, 5.8_
  - [x] 15.5 Implementar la Página_Registro pública
    - Ruta diferida `/r`, mobile-first desde 360 px, Id_Dispositivo con `crypto.randomUUID()` en `localStorage`, recuerda la última matrícula, mensajes para 404/409/410/429, confirmación con nombre, estado y hora
    - _Requirements: 6.1, 6.4, 6.10, 6.11, 14.4_
  - [x] 15.6 Implementar el dashboard
    - Tabla por alumno, resaltado < 80 %, gráfica de barras con Recharts, filtro por fechas, mensaje "Sin sesiones registradas"
    - _Requirements: 8.3, 8.5, 8.6, 8.7_
  - [x] 15.7 Implementar historial de sesiones, corrección y descarga de reportes
    - Historial paginado, edición de estado por alumno, botones PDF y XLSX con rango opcional
    - _Requirements: 7.1, 7.2, 7.4, 9.1_
  - [x] 15.8 Implementar el aviso de privacidad
    - Página `/privacidad` y enlaces desde la Página_Registro y el registro de profesores
    - _Requirements: 11.1_
  - [ ]* 15.9 Escribir pruebas con Vitest y React Testing Library
    - Generación y reutilización del Id_Dispositivo, mensaje genérico de login, resaltado < 80 %, mensaje sin sesiones
    - _Requirements: 1.5, 6.10, 6.11, 8.5, 8.6_

- [x] 16. Crear datos de prueba
  - [x] 16.1 Escribir `scripts/seed-local` (PowerShell y Bash)
    - Crea un profesor local, dos grupos, alumnos desde un CSV de ejemplo y sesiones históricas con registros
    - _Requirements: 16.1_

- [x] 17. Checkpoint: sistema completo en local
  - `docker compose up`, `npm run dev`, seed y recorrido manual completo profesor → QR → celular → dashboard → reporte. Preguntar al usuario si surge alguna duda.

- [x] 18. Escribir la infraestructura con AWS SAM
  - [x] 18.1 Definir la tabla de DynamoDB y los buckets de S3
    - `infra/template.yaml`: tabla bajo demanda con `GSI1`, `GSI2`, TTL y cifrado; bucket de archivos con Block Public Access, SSE-S3, CORS para PUT desde CloudFront y regla de ciclo de vida de 1 día en `reports/`
    - _Requirements: 9.5, 12.4, 12.6, 13.2_
  - [x] 18.2 Definir Cognito User Pool y App Client
    - Verificación por correo, política de contraseñas, cliente sin secreto para SPA
    - _Requirements: 1.1, 1.2, 1.3_
  - [x] 18.3 Definir la función Lambda
    - Java 21, arm64, 1024 MB, SnapStart con `AutoPublishAlias: live`, rol con acciones y recursos explícitos, parámetro SSM referenciado por nombre, grupo de logs con retención de 7 días
    - _Requirements: 12.1, 12.2, 13.2, 13.3, 14.3_
  - [x] 18.4 Definir la HTTP API
    - Autorizador JWT de Cognito, rutas `/api/v1/public/{proxy+}` sin autorizador, CORS con el dominio de CloudFront, throttling 20 rps / ráfaga 50
    - _Requirements: 1.6, 12.3, 12.5, 13.4_
  - [x] 18.5 Definir el bucket del frontend y CloudFront
    - Origin Access Control, redirección a HTTPS, fallback a `index.html` para rutas de la SPA
    - _Requirements: 12.4, 12.5_
  - [x] 18.6 Definir Budget, alarma y notificaciones
    - `AWS::Budgets::Budget` de 1 USD con avisos al 80 % y 100 %, alarma de errores de Lambda > 5 en 5 min, tema SNS con suscripción de correo por parámetro
    - _Requirements: 13.1, 15.3_
  - [x] 18.7 Crear la configuración por ambiente
    - `infra/samconfig.toml` con entornos `dev` y `prod` y `infra/params/{dev,prod}.json`
    - _Requirements: 16.7_

- [x] 19. Crear los scripts de despliegue y limpieza
  - [x] 19.1 Escribir `scripts/deploy` (PowerShell y Bash)
    - Crea la clave HMAC en SSM si no existe, `sam build` y `sam deploy`, compila el frontend con las salidas del stack, sube a S3 e invalida CloudFront
    - _Requirements: 12.2, 16.7_
  - [x] 19.2 Escribir `scripts/destroy` (PowerShell y Bash)
    - Vacía los buckets, elimina el stack y el parámetro SSM, y verifica que no queden recursos
    - _Requirements: 13.5_
  - [x] 19.3 Escribir `scripts/smoke-test`
    - Crea un usuario de prueba en Cognito, recorre grupo → alumno → sesión → registro → dashboard → reporte y limpia
    - _Requirements: 1.6, 6.2, 9.1_
  - [ ]* 19.4 Escribir la prueba de carga con k6
    - 100 registros concurrentes en una sesión; reporta p95 en caliente y en frío
    - _Requirements: 14.1, 14.2, 14.3_

- [x] 20. Checkpoint: despliegue en `dev`
  - Desplegar en `dev`, ejecutar la prueba de humo y revisar logs JSON y el Budget en la consola. Preguntar al usuario si surge alguna duda.

- [x] 21. Configurar GitHub Actions
  - [x] 21.1 Crear el workflow del backend
    - En push y pull request: `mvn verify` con Spotless, Checkstyle, pruebas y JaCoCo; publicar el reporte de cobertura
    - _Requirements: 16.3, 16.4_
  - [x] 21.2 Crear el workflow del frontend
    - `npm ci`, lint, Vitest y build
    - _Requirements: 16.3_
  - [x] 21.3 Crear el workflow de seguridad e infraestructura
    - Gitleaks, OWASP Dependency-Check con CVSS ≥ 7, `npm audit --audit-level=high`, `sam validate --lint`, cfn-nag, lint de `openapi.yaml`
    - _Requirements: 10.4, 12.7_
  - [x] 21.4 Crear el workflow de despliegue manual
    - `workflow_dispatch` por ambiente con OIDC hacia un rol de despliegue de mínimo privilegio; ejecuta `scripts/deploy` y la prueba de humo
    - _Requirements: 12.1, 16.7_

- [x] 22. Escribir la documentación final
  - [x] 22.1 Escribir el `README.md`
    - Descripción, diagrama Mermaid, tecnologías, enlace a la demo, ejecución local, despliegue, costos estimados con fuentes, cómo destruir todo, decisiones (enlace a los ADR) y aprendizajes
    - _Requirements: 13.5, 16.5, 16.6_
  - [x] 22.2 Agregar capturas y GIF de la demo
    - Grabar el flujo profesor → QR → celular → dashboard y guardarlo en `docs/images/`
    - _Requirements: 16.6_

- [x] 23. Checkpoint final
  - Verificar que el CI esté en verde, que la demo funcione y que el README esté completo. Preguntar al usuario si surge alguna duda.

## Notes

- Las tareas con `*` son opcionales. Las pruebas de propiedades usan jqwik con al menos 100 intentos y la etiqueta `Feature: asistencia-qr, Property N`.
- Cada propiedad del diseño tiene exactamente una tarea de prueba: P1 3.4, P2 3.5, P3 3.7, P4 3.8, P5 3.2, P6 7.2, P7 7.3, P8 7.4, P9 10.5, P10 10.3, P11 10.8, P12 11.2, P13 11.3, P14 5.3, P15 6.3, P16 12.2, P17 3.10, P18 10.6.
- Hacer un commit con Conventional Commits al terminar cada subtarea (por ejemplo, `feat(attendance): add device lock on registration`).
- Los checkpoints son puntos para validar con el usuario antes de seguir.

## Task Dependency Graph

```json
{
  "waves": [
    { "id": 0, "tasks": ["1.1"] },
    { "id": 1, "tasks": ["1.2", "1.3"] },
    { "id": 2, "tasks": ["1.4", "2.1"] },
    { "id": 3, "tasks": ["2.2", "3.1", "3.3", "3.6", "3.9"] },
    { "id": 4, "tasks": ["3.2", "3.4", "3.5", "3.7", "3.8", "3.10"] },
    { "id": 5, "tasks": ["4"] },
    { "id": 6, "tasks": ["5.1", "6.1", "7.1"] },
    { "id": 7, "tasks": ["5.2", "6.2", "7.2", "7.3", "7.4", "7.5"] },
    { "id": 8, "tasks": ["5.3", "5.4", "5.5", "6.3", "6.4", "6.5", "7.6"] },
    { "id": 9, "tasks": ["8"] },
    { "id": 10, "tasks": ["9.1", "10.1", "10.2", "11.1"] },
    { "id": 11, "tasks": ["9.2", "10.3", "11.2", "11.3", "12.1"] },
    { "id": 12, "tasks": ["9.3", "10.4", "11.4", "12.2", "12.3"] },
    { "id": 13, "tasks": ["10.5", "10.6", "10.7", "12.4"] },
    { "id": 14, "tasks": ["10.8", "10.9", "10.10"] },
    { "id": 15, "tasks": ["13.1"] },
    { "id": 16, "tasks": ["14"] },
    { "id": 17, "tasks": ["15.1", "16.1"] },
    { "id": 18, "tasks": ["15.2"] },
    { "id": 19, "tasks": ["15.3", "15.4", "15.5", "15.6", "15.7", "15.8"] },
    { "id": 20, "tasks": ["15.9"] },
    { "id": 21, "tasks": ["17"] },
    { "id": 22, "tasks": ["18.1", "18.2", "18.7"] },
    { "id": 23, "tasks": ["18.3", "18.5", "18.6"] },
    { "id": 24, "tasks": ["18.4"] },
    { "id": 25, "tasks": ["19.1", "19.2"] },
    { "id": 26, "tasks": ["19.3"] },
    { "id": 27, "tasks": ["19.4"] },
    { "id": 28, "tasks": ["20"] },
    { "id": 29, "tasks": ["21.1", "21.2", "21.3"] },
    { "id": 30, "tasks": ["21.4"] },
    { "id": 31, "tasks": ["22.1", "22.2"] },
    { "id": 32, "tasks": ["23"] }
  ]
}
```
