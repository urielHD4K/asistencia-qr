# Design Document

## Overview

AsistenciaQR es una aplicación serverless con dos clientes: el profesor autenticado (panel web) y el alumno anónimo (página pública abierta desde el QR). El backend es una sola aplicación Spring Boot 3 sobre Java 21, empaquetada como una función Lambda con `aws-serverless-java-container` y SnapStart, expuesta por API Gateway HTTP API. Los datos viven en una tabla de DynamoDB con diseño single-table; los CSV y reportes, en un bucket privado de S3. Cognito autentica a los profesores y API Gateway valida sus JWT antes de invocar la Lambda.

### Decisiones clave

| # | Decisión | Alternativa descartada | Motivo principal | ADR |
|---|---|---|---|---|
| 1 | Una Lambda monolítica con Spring Boot y `aws-serverless-java-container` | Una Lambda por endpoint | Un solo artefacto, un solo arranque en frío que SnapStart mitiga, y desarrollo local idéntico a un Spring Boot normal | 0001 |
| 2 | DynamoDB single-table | Una tabla por entidad | Los patrones de acceso son pocos y conocidos; una tabla da consultas de una sola llamada, transacciones entre entidades y menos recursos en SAM | 0002 |
| 3 | Token QR rotativo firmado con HMAC-SHA256, sin estado | Token aleatorio guardado en DynamoDB | La verificación no requiere lectura; una foto del QR deja de servir en 30 s | 0003 |
| 4 | Alumno sin cuenta, identificado por matrícula; un Id_Dispositivo registra una sola matrícula por sesión | Alumnos en Cognito, o vincular la matrícula a un dispositivo fijo | Cero fricción en clase y sin costo por usuario activo; el QR rotativo y el candado por dispositivo dificultan registrar a otros | 0004, 0010 |
| 5 | Autorizador JWT nativo de API Gateway con Cognito | Validar JWT dentro de Spring Security | Las peticiones sin token se rechazan sin invocar ni pagar la Lambda | 0005 |
| 6 | Ausencias derivadas al leer, no materializadas por un proceso | EventBridge Scheduler que cierra sesiones y escribe ausencias | Sin infraestructura extra ni costo; el resultado observable es el mismo | 0006 |
| 7 | React + Vite + TypeScript en S3 + CloudFront | HTML/CSS/JS sin framework | Ruteo, sesión de Cognito con Amplify Auth, gráficas y formularios con menos código propio | 0007 |
| 8 | Reportes síncronos con OpenPDF y Apache POI | Generación asíncrona con SQS | Un grupo tiene a lo sumo cientos de filas; se genera en < 2 s | 0008 |
| 9 | Desarrollo local con Docker Compose: DynamoDB Local + Adobe S3Mock + perfil `local` con autenticación simulada | LocalStack | Imágenes ligeras con licencia Apache 2.0, sin cuenta ni token | 0009 |

### Estimación de costos

Con tráfico de demo (menos de 10 000 peticiones al mes) el costo esperado es de 0 a 0.10 USD mensuales. La capa gratuita permanente de Lambda incluye 1 millón de peticiones y 400 000 GB-segundos al mes ([precios de Lambda](https://aws.amazon.com/en/lambda/pricing/)). La capa gratuita de API Gateway HTTP API cubre 1 millón de llamadas al mes durante 12 meses ([precios de API Gateway](https://aws.amazon.com/api-gateway/pricing/)); después, el primer tramo cuesta alrededor de 1.00 USD por millón ([costgoat](https://costgoat.com/pricing/amazon-api-gateway)). DynamoDB bajo demanda, S3, CloudFront, Cognito, Parameter Store estándar y CloudWatch con retención de 7 días quedan dentro de sus capas gratuitas a este volumen. El README publicará una tabla verificada al momento del despliegue.

## Architecture

```mermaid
flowchart LR
    subgraph Clientes
        P[Profesor - navegador]
        A[Alumno - celular]
    end

    subgraph Edge
        CF[CloudFront + OAC]
        S3W[(S3 frontend - privado)]
    end

    subgraph Auth
        COG[Cognito User Pool]
    end

    subgraph Backend
        APIGW[API Gateway HTTP API - JWT authorizer + throttling]
        L[Lambda Java 21 arm64 - Spring Boot 3 + SnapStart]
    end

    subgraph Datos
        DDB[(DynamoDB - tabla única)]
        S3F[(S3 archivos - csv/ y reports/)]
        SSM[SSM Parameter Store - clave HMAC]
    end

    subgraph Operacion
        CW[CloudWatch Logs + Alarma]
        BUD[AWS Budget 1 USD]
        SNS[SNS - correo]
    end

    P --> CF
    A --> CF
    CF --> S3W
    P -- login --> COG
    P -- Bearer JWT --> APIGW
    A -- /public --> APIGW
    APIGW -- valida JWT --> COG
    APIGW --> L
    L --> DDB
    L --> S3F
    L -- al iniciar --> SSM
    P -- URL prefirmada PUT/GET --> S3F
    L --> CW
    CW --> SNS
    BUD --> SNS
```

### Flujo de registro de asistencia

```mermaid
sequenceDiagram
    participant Pr as Profesor (Frontend)
    participant Al as Alumno (Frontend)
    participant API as API (Lambda)
    participant DB as DynamoDB

    Pr->>API: POST /groups/{gid}/sessions
    API->>DB: Put OPEN_SESSION condicional + Put SESSION
    API-->>Pr: 201 sesión ABIERTA
    loop cada 25 s
        Pr->>API: GET /groups/{gid}/sessions/{sid}/qr
        API-->>Pr: token firmado (30 s) + PNG del QR + asistentes
    end
    Al->>Al: escanea QR, abre /r?t=token
    Al->>API: GET /public/sessions?token=...
    API-->>Al: nombre del grupo
    Al->>API: POST /public/attendance {token, matricula, deviceId}
    API->>API: verifica rate limit (dispositivo e IP), firma y expiración
    API->>DB: GetItem SESSION y ENROLLMENT
    API->>DB: TransactWrite ATTENDANCE + DEVICE con attribute_not_exists
    alt dispositivo ya usado con otra matrícula
        API->>DB: UpdateItem SESSION ADD blockedAttempts 1
        API-->>Al: 409 DEVICE_ALREADY_USED
    else ok
        API-->>Al: 201 PRESENTE o RETARDO
    end
```

### Capas del backend

```mermaid
flowchart TD
    C[controller] --> S[service - interfaz]
    S --> SI[service impl]
    SI --> R[repository]
    SI --> U[util]
    SI --> M[mapper]
    C --> D[dto]
    M --> D
    M --> DO[domain]
    R --> DO
    R --> DDB[(DynamoDB Enhanced Client)]
    CFG[config] -.beans.-> R
    EX[exception - RestControllerAdvice] -.maneja.-> C
```

Las reglas de dependencia (controllers solo usan services; solo `repository` importa el SDK de DynamoDB; `service` no importa `org.springframework.http` ni `jakarta.servlet`) se verifican con pruebas de ArchUnit.

## Components and Interfaces

### Backend: paquetes

| Paquete | Contenido |
|---|---|
| `config` | `DynamoDbConfig` (cliente y `DynamoDbEnhancedClient`, endpoint configurable para local), `S3Config` (`S3Client`, `S3Presigner`), `SecurityConfig` (extrae `sub` del contexto de API Gateway; en perfil `local`, de la cabecera `X-Debug-User`), `CorsConfig`, `ClockConfig` (`Clock` inyectable), `QrSigningKeyConfig` (lee la clave de SSM al iniciar, antes del snapshot de SnapStart), `LoggingConfig` (filtro MDC con `requestId` y `path`) |
| `controller` | `GroupController`, `StudentController`, `CsvImportController`, `ClassSessionController`, `AttendanceController` (profesor), `PublicAttendanceController`, `DashboardController`, `ReportController` |
| `service` | `GroupService`, `StudentService`, `CsvImportService`, `ClassSessionService`, `AttendanceService`, `DashboardService`, `ReportService`, `RateLimitService`, cada uno con su `*Impl` |
| `repository` | `GroupRepository`, `StudentRepository`, `EnrollmentRepository`, `ClassSessionRepository`, `AttendanceRepository`, `RateLimitRepository`, `FileStorageRepository` (S3) |
| `mapper` | `GroupMapper`, `StudentMapper`, `ClassSessionMapper`, `AttendanceMapper` (MapStruct) |
| `domain` | `Group`, `Student`, `Enrollment`, `ClassSession`, `AttendanceRecord`, `AttendanceStatus`, `SessionStatus`, `AttendanceSummary` |
| `dto` | records `*Request` / `*Response` con anotaciones Jakarta Validation |
| `exception` | `ResourceNotFoundException`, `ConflictException`, `DeviceAlreadyUsedException`, `QrTokenExpiredException`, `InvalidCsvException`, `RateLimitExceededException`, `GlobalExceptionHandler`, `ApiError` |
| `util` | `QrTokenSigner`, `QrImageGenerator` (ZXing), `CsvStudentParser` (Apache Commons CSV), `AttendanceClassifier`, `AttendanceCalculator`, `PdfReportWriter` (OpenPDF), `XlsxReportWriter` (Apache POI), `DateTimeUtils`, `SensitiveDataMasker`, `InputValidators` |

### Interfaces principales de servicio

```java
public interface ClassSessionService {
    ClassSession start(String teacherId, String groupId, StartSessionCommand command);
    ClassSession close(String teacherId, String groupId, String sessionId);
    QrTicket issueQr(String teacherId, String groupId, String sessionId);
    Page<ClassSession> history(String teacherId, String groupId, String cursor);
}

public interface AttendanceService {
    AttendanceRecord register(String qrToken, String studentId, UUID deviceId, String clientIp);
    List<AttendanceRecord> listBySession(String teacherId, String groupId, String sessionId);
    AttendanceRecord correct(String teacherId, String groupId, String sessionId,
                             String studentId, AttendanceStatus status);
}

public interface CsvImportService {
    UploadTicket requestUpload(String teacherId, String groupId);
    CsvImportResult process(String teacherId, String groupId, String uploadId);
}
```

### Utilidades puras (núcleo de las pruebas de propiedades)

```java
// util/QrTokenSigner
String sign(QrTokenPayload payload);                       // base64url(json) + "." + base64url(hmac)
QrTokenPayload verify(String token, Instant now);          // lanza QrTokenExpiredException

// util/AttendanceClassifier
Optional<AttendanceStatus> classify(Instant startedAt, Duration lateThreshold,
                                    Duration sessionDuration, Instant registeredAt);

// util/AttendanceCalculator
AttendanceSummary summarize(List<Enrollment> enrolled, List<ClassSession> closedSessions,
                            List<AttendanceRecord> records, DateRange range);

// util/CsvStudentParser
CsvParseResult parse(InputStream csv, Set<String> alreadyEnrolled);
```

`QrTokenPayload` contiene `v` (versión), `sid` (sessionId), `gid` (groupId), `sat` (inicio de sesión, epoch s) y `exp` (epoch s). La firma se compara en tiempo constante con `MessageDigest.isEqual`.

### API REST

Prefijo `/api/v1`. Todas las rutas, salvo `/public/**`, exigen JWT de Cognito. `{gid}` y `{sid}` son ULID.

| Método | Ruta | Descripción | Éxito | Errores | Req. |
|---|---|---|---|---|---|
| GET | `/groups` | Grupos del profesor con porcentaje | 200 | 401 | 2.2, 8.8 |
| POST | `/groups` | Crear grupo | 201 | 400, 409 | 2.1, 2.6 |
| GET | `/groups/{gid}` | Detalle | 200 | 404 | 2.5 |
| PUT | `/groups/{gid}` | Actualizar | 200 | 400, 404, 409 | 2.3 |
| DELETE | `/groups/{gid}` | Eliminar en cascada | 204 | 404 | 2.4 |
| GET | `/groups/{gid}/students` | Alumnos ordenados por nombre | 200 | 404 | 3.4 |
| POST | `/groups/{gid}/students` | Alta individual | 201 | 400, 404, 409 | 3.1-3.3 |
| DELETE | `/groups/{gid}/students/{matricula}` | Baja del grupo | 204 | 404 | 3.5 |
| DELETE | `/students/{matricula}` | Anonimizar alumno (solo si está en un grupo propio) | 204 | 404 | 11.2 |
| POST | `/groups/{gid}/imports` | URL prefirmada PUT para CSV | 201 | 404 | 4.1 |
| POST | `/groups/{gid}/imports/{uploadId}/process` | Procesar CSV | 200 | 400, 404 | 4.2-4.6 |
| POST | `/groups/{gid}/sessions` | Iniciar sesión | 201 | 400, 404, 409 | 5.1-5.4 |
| GET | `/groups/{gid}/sessions?cursor=` | Historial (20 por página) | 200 | 404 | 7.4 |
| POST | `/groups/{gid}/sessions/{sid}/close` | Cerrar | 200 | 404, 409 | 5.8 |
| GET | `/groups/{gid}/sessions/{sid}/qr` | Token + PNG base64 + asistentes + intentos bloqueados | 200 | 404, 409 | 5.5, 5.6 |
| GET | `/groups/{gid}/sessions/{sid}/attendance` | Registros con ausentes derivados + intentos bloqueados | 200 | 404 | 5.9, 7.1 |
| PUT | `/groups/{gid}/sessions/{sid}/attendance/{matricula}` | Corrección manual | 200 | 400, 404 | 7.2, 7.3 |
| GET | `/groups/{gid}/dashboard?from=&to=` | Porcentajes | 200 | 400, 404 | 8.1-8.4 |
| POST | `/groups/{gid}/reports` | `{format, from, to}` → URL de descarga | 201 | 400, 404 | 9.1-9.4 |
| GET | `/public/sessions?token=` | Nombre de grupo para la página | 200 | 410 | 6.1 |
| POST | `/public/attendance` | `{token, matricula, deviceId}` | 201 | 400, 404, 409, 410, 429 | 6.2-6.15 |

La especificación completa vive en `docs/api/openapi.yaml`.

### Frontend (React + Vite + TypeScript)

| Ruta | Pantalla | Req. |
|---|---|---|
| `/login`, `/signup`, `/verify` | Autenticación con Amplify Auth (solo módulo Auth) | 1 |
| `/groups` | Vista general con porcentaje por grupo | 2, 8.8 |
| `/groups/:gid` | Alumnos, carga CSV, historial de sesiones | 3, 4, 7 |
| `/groups/:gid/live/:sid` | QR a pantalla completa, cuenta regresiva, asistentes | 5.6 |
| `/groups/:gid/dashboard` | Tabla y gráfica de barras (Recharts), resaltado < 80 % | 8 |
| `/r?t=...` | Página_Registro pública, mobile-first; genera el Id_Dispositivo con `crypto.randomUUID()` y lo guarda en `localStorage` (`aqr.deviceId`) | 6, 11.1 |
| `/privacidad` | Aviso de privacidad | 11.1 |

Cliente HTTP único (`apiClient.ts`) que adjunta el JWT y traduce `ApiError` a mensajes. Sin librería de estado global: React Query para datos remotos. Presupuesto de la Página_Registro: bundle propio separado (lazy route) de menos de 80 KB gzip para cumplir 14.4.

## Data Models

### Tabla `asistenciaqr-{env}`

- Clave primaria: `PK` (String), `SK` (String).
- `GSI1` (`GSI1PK`, `GSI1SK`): registros y grupos por alumno (anonimización).
- `GSI2` (`GSI2PK`, `GSI2SK`): asistencia por grupo ordenada por fecha (dashboard y reportes).
- TTL en el atributo `expiresAt`.
- Modo bajo demanda, cifrado con clave administrada por AWS, PITR desactivado en `dev`.

| Entidad | PK | SK | GSI1PK / GSI1SK | GSI2PK / GSI2SK | Atributos |
|---|---|---|---|---|---|
| Group | `TEACHER#{sub}` | `GROUP#{gid}` | | | name, subject, period, createdAt |
| GroupNameLock | `TEACHER#{sub}` | `GROUPNAME#{period}#{nombreNormalizado}` | | | gid |
| Student | `STUDENT#{matricula}` | `PROFILE` | | | name, email, anonymized |
| Enrollment | `GROUP#{gid}` | `STUDENT#{matricula}` | `STUDENT#{matricula}` / `GROUP#{gid}` | | name, email, enrolledAt |
| ClassSession | `GROUP#{gid}` | `SESSION#{startedAt}#{sid}` | | | sid, durationMin, lateMin, closedAt, groupName, blockedAttempts |
| DeviceLock | `SESSION#{sid}` | `DEVICE#{sha256(deviceId)}` | | | matricula, expiresAt (fin de sesión + 1 día) |
| OpenSessionLock | `GROUP#{gid}` | `OPEN_SESSION` | | | sid, startedAt, endsAt |
| AttendanceRecord | `SESSION#{sid}` | `STUDENT#{matricula}` | `STUDENT#{matricula}` / `ATT#{sid}` | `GROUP#{gid}` / `{startedAt}#{sid}#{matricula}` | status, recordedAt, manual, updatedAt |
| RateLimit | `RATE#IP#{sha256(ip)}` o `RATE#DEV#{sha256(deviceId)}` | `{epochMinute}` | | | count, expiresAt (+2 min) |
| CsvUpload | `GROUP#{gid}` | `UPLOAD#{uploadId}` | | | s3Key, expiresAt (+1 h) |

`AttendanceCalculator` solo cuenta para cada alumno las sesiones iniciadas después de su `enrolledAt`, para que una inscripción tardía no genere ausencias retroactivas (ADR 0006). En las propiedades 11 y 12, "sesiones cerradas" significa las sesiones cerradas aplicables al alumno.

`startedAt` se guarda en ISO-8601 UTC, por lo que el orden lexicográfico es cronológico. `ClassSession.SK` se deriva de `sat` y `sid` del Token_QR, así que el registro de asistencia lee la sesión con un `GetItem` sin índice adicional.

### Patrones de acceso

| # | Patrón | Operación | Req. |
|---|---|---|---|
| AP1 | Grupos de un profesor | Query `PK=TEACHER#sub, begins_with(SK,"GROUP#")` | 2.2 |
| AP2 | Grupo por id con verificación de dueño | GetItem `TEACHER#sub / GROUP#gid` (no existe → 404) | 2.5 |
| AP3 | Crear grupo sin duplicado | TransactWrite: Put Group + Put GroupNameLock con `attribute_not_exists` | 2.1, 2.6 |
| AP4 | Alumnos de un grupo | Query `PK=GROUP#gid, begins_with(SK,"STUDENT#")`; orden por nombre en memoria | 3.4 |
| AP5 | Inscribir alumno | TransactWrite: Put Student (si no existe) + Put Enrollment con `attribute_not_exists` | 3.1-3.3 |
| AP6 | Inscripción masiva | BatchWrite de 25 en 25 tras filtrar duplicados con AP4 | 4.2 |
| AP7 | Iniciar sesión | TransactWrite: Put OpenSessionLock con `attribute_not_exists(PK) OR endsAt < :now` + Put ClassSession | 5.1, 5.4 |
| AP8 | Historial de sesiones | Query `PK=GROUP#gid, begins_with(SK,"SESSION#")`, `ScanIndexForward=false`, `Limit=20`, cursor = LastEvaluatedKey en base64 | 7.4 |
| AP9 | Registrar asistencia | GetItem Enrollment + GetItem ClassSession + TransactWrite (Put AttendanceRecord + Put DeviceLock, ambos con `attribute_not_exists(PK)`). Si falla la condición, GetItem DeviceLock decide el código: matrícula igual → `CONFLICT`; distinta → `DEVICE_ALREADY_USED` y UpdateItem `ADD blockedAttempts :1` en ClassSession | 6.2-6.8, 6.13-6.15 |
| AP10 | Asistentes de una sesión | Query `PK=SESSION#sid, begins_with(SK,"STUDENT#")`, `Select=COUNT` para el contador en vivo | 5.6, 7.1 |
| AP11 | Asistencia de un grupo por rango | Query GSI2 `GSI2PK=GROUP#gid, GSI2SK BETWEEN from AND to~` | 8, 9 |
| AP12 | Registros y grupos de un alumno | Query GSI1 `GSI1PK=STUDENT#matricula` | 11.2 |
| AP13 | Rate limit | UpdateItem `ADD count :1` con `ReturnValues=UPDATED_NEW`, primero sobre `RATE#DEV#…` (límite 10) y, si pasa, sobre `RATE#IP#…` (límite 300); límites en `app.rate-limit.per-device-per-minute` y `app.rate-limit.per-ip-per-minute` (ADR 0011) | 6.9 |
| AP14 | Eliminar grupo | Query de cada prefijo + BatchWrite Delete | 2.4 |

### Por qué single-table

Todos los accesos parten de una entidad dueña conocida (profesor, grupo, sesión o alumno), y las escrituras críticas (grupo + candado de nombre, sesión + candado de sesión abierta, alumno + inscripción) necesitan transacciones entre tipos de entidad. Con una sola tabla, cada pantalla se resuelve en una o dos consultas, SAM declara un solo recurso con un solo permiso IAM, y el modelo demuestra el diseño orientado a patrones de acceso propio de DynamoDB. El costo es mayor complejidad al leer el modelo; se mitiga con esta tabla, prefijos explícitos y clases de clave (`Keys.group(gid)`) en `repository`. Detalle en ADR 0002.

### Formato de Error_Estándar

```json
{
  "timestamp": "2026-12-29T15:04:05Z",
  "status": 400,
  "error": "Bad Request",
  "code": "VALIDATION_ERROR",
  "message": "La petición contiene campos inválidos",
  "path": "/api/v1/groups",
  "fieldErrors": [{ "field": "period", "message": "Debe tener formato AAAA-N" }]
}
```

Códigos: `VALIDATION_ERROR`, `UNAUTHORIZED`, `NOT_FOUND`, `CONFLICT`, `DEVICE_ALREADY_USED`, `QR_EXPIRED`, `INVALID_CSV`, `RATE_LIMITED`, `INTERNAL_ERROR`.

### Reglas de validación

| Campo | Regla |
|---|---|
| matrícula | `^[A-Za-z0-9]{4,20}$`, se normaliza a mayúsculas |
| nombre de alumno | 2 a 120 caracteres tras `trim` |
| correo | `@Email` y máximo 254 caracteres |
| nombre / materia de grupo | 3 a 80 caracteres tras `trim` |
| periodo | `^\d{4}-[1-3]$` |
| duración | 1 a 30 |
| umbral de retardo | 0 a duración − 1 |
| formato de reporte | `PDF` o `XLSX` |
| deviceId | UUID v4 (`^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$`, sin distinguir mayúsculas) |

## Error Handling

| Situación | Excepción | HTTP | code |
|---|---|---|---|
| Bean Validation falla (`MethodArgumentNotValidException`, `ConstraintViolationException`) | | 400 | VALIDATION_ERROR |
| JSON mal formado | `HttpMessageNotReadableException` | 400 | VALIDATION_ERROR |
| Token JWT ausente o inválido | rechazado por API Gateway; en local por `SecurityConfig` | 401 | UNAUTHORIZED |
| Recurso inexistente o de otro profesor | `ResourceNotFoundException` | 404 | NOT_FOUND |
| `ConditionalCheckFailedException` o `TransactionCanceledException` por condición | `ConflictException` | 409 | CONFLICT |
| Id_Dispositivo ya registró otra matrícula en la sesión | `DeviceAlreadyUsedException` | 409 | DEVICE_ALREADY_USED |
| Firma inválida, token vencido o sesión cerrada | `QrTokenExpiredException` | 410 | QR_EXPIRED |
| Encabezado incorrecto o más de 500 filas | `InvalidCsvException` | 400 | INVALID_CSV |
| Más de 10 intentos por minuto del mismo Id_Dispositivo o más de 300 de la misma IP | `RateLimitExceededException` | 429 | RATE_LIMITED |
| Cualquier otra | `Exception` | 500 | INTERNAL_ERROR |

- Los repositorios traducen las excepciones del SDK a excepciones de dominio; los services nunca ven clases del SDK.
- Para no revelar existencia de recursos ajenos, un grupo de otro profesor responde 404, igual que uno inexistente.
- Los 5xx se registran en nivel ERROR con `requestId` y la clase de la excepción; el cuerpo solo lleva el mensaje genérico.
- `SensitiveDataMasker` es un `MessageConverter` de Logback que enmascara correos, tokens (`xxx.yyy` base64url), UUID de dispositivo y matrículas (se conservan los dos últimos caracteres).
- Logs en JSON con `logstash-logback-encoder`; `requestId` proviene del contexto de Lambda.

### Seguridad en la infraestructura

- Rol de la Lambda con acciones explícitas (`dynamodb:GetItem`, `PutItem`, `UpdateItem`, `DeleteItem`, `Query`, `BatchWriteItem`, `TransactWriteItems` sobre la tabla y sus índices; `s3:PutObject`, `GetObject`, `DeleteObject` sobre `csv/*` y `reports/*`; `ssm:GetParameter` sobre un parámetro; `kms:Decrypt` sobre la clave `aws/ssm`).
- CORS de API Gateway: `AllowOrigins` = dominio de CloudFront del ambiente; en local, `CorsConfig` permite `http://localhost:5173`.
- Buckets con `BlockPublicAccess` completo, `BucketEncryption` SSE-S3, y política del bucket web que solo admite el OAC de CloudFront.
- CI con Gitleaks (secretos) y OWASP Dependency-Check con `failBuildOnCVSS=7` y `npm audit --audit-level=high`.
- Despliegue desde GitHub Actions con OIDC hacia un rol de despliegue, sin llaves de acceso guardadas.

## Testing Strategy

### Niveles

| Nivel | Herramientas | Alcance |
|---|---|---|
| Unitarias | JUnit 5, Mockito, AssertJ | Services con repositorios simulados; `util` completo |
| Propiedades | jqwik 1.9 (motor de JUnit 5), 100 intentos mínimo por propiedad | Propiedades 1 a 18 en `util` y services |
| Capa web | `@WebMvcTest` + MockMvc | Validación (incluido `deviceId`, 6.12), códigos HTTP, `ApiError`, CORS |
| Integración | Testcontainers con `amazon/dynamodb-local` y `adobe/s3mock` | Repositorios, transacciones, escrituras condicionales concurrentes (6.8, 6.14), TTL del DeviceLock (11.4), cascada (2.4), anonimización (11.2), paginación (7.4), URLs prefirmadas |
| Arquitectura | ArchUnit | Reglas de capas (16.2) |
| Frontend | Vitest + React Testing Library | Formularios, página de registro (generación y reutilización del Id_Dispositivo, 6.10, 6.11), resaltado < 80 %, mensaje sin sesiones |
| Infraestructura | `sam validate --lint` y cfn-nag en CI | Requisitos 12, 13, 15.3 |
| Carga | k6 contra `dev` (manual, documentado) | 100 registros concurrentes, p95 (14.1-14.3) |
| Humo | Script `scripts/smoke-test.sh` después del despliegue | Flujo completo profesor → QR → alumno |

Cobertura con JaCoCo: regla `BUNDLE` con mínimo 0.80 de líneas para `com.urielhernandez.asistenciaqr.service.*` y `...util.*`; el build falla por debajo (16.4).

Los criterios clasificados como UI, IaC o efecto secundario (1.x, 5.6, 6.1, 6.4, 8.5-8.8, 9.5, 11.1, 12.x, 13.x, 15.x, 16.x) no usan pruebas de propiedades; se cubren con ejemplos, integración o validación de plantilla según la tabla anterior.

### Configuración de jqwik

Cada clase de propiedad se anota con `@Property(tries = 100)` como mínimo y una etiqueta `@Label("Feature: asistencia-qr, Property N: ...")`. Los generadores (`@Provide`) viven junto a la prueba en `src/test/java/.../util/` y `.../service/`. El `Clock` se inyecta como `Clock.fixed` para que las propiedades temporales sean deterministas.

## Correctness Properties

*Una propiedad es una característica que debe cumplirse en todas las ejecuciones válidas del sistema. Sirve de puente entre la especificación legible y las garantías verificables por máquina.*

### Property 1: Round trip del Token_QR

*Para todo* payload válido (sid, gid, sat, exp) y todo instante `now < exp`, `verify(sign(payload), now)` devuelve un payload igual al original.

**Validates: Requirements 5.5, 6.2**

### Property 2: Integridad y expiración del Token_QR

*Para todo* token firmado, cualquier alteración de uno o más caracteres de su payload o firma, cualquier firma con otra clave, y cualquier instante `now >= exp`, hacen que `verify` lance `QrTokenExpiredException`.

**Validates: Requirements 5.5, 6.5**

### Property 3: Clasificación de asistencia por tiempo transcurrido

*Para todo* inicio, duración `d` (1 a 30 min), umbral `t` (0 ≤ t < d) e instante de registro `r`, `classify` devuelve PRESENTE si `r - inicio < t`, RETARDO si `t ≤ r - inicio < d`, y vacío (sesión cerrada) si `r - inicio ≥ d` o `r < inicio`.

**Validates: Requirements 5.7, 6.2, 6.3, 6.5**

### Property 4: Validación de parámetros de sesión

*Para todo* par entero (d, t), la solicitud de inicio de sesión es aceptada si y solo si `1 ≤ d ≤ 30` y `0 ≤ t < d`.

**Validates: Requirements 5.3**

### Property 5: Validadores de entrada

*Para toda* cadena generada, los validadores de matrícula, nombre de alumno, correo, nombre de grupo, materia y periodo la aceptan si y solo si cumple la regla de la tabla de validación, y la matrícula aceptada se normaliza a mayúsculas sin cambiar su longitud.

**Validates: Requirements 2.1, 3.1, 10.1**

### Property 6: Round trip del CSV

*Para toda* lista de filas válidas (incluidos nombres con comas, comillas, acentos y ñ), escribirlas como CSV UTF-8 con encabezado `matricula,nombre,correo` y parsearlas devuelve las mismas filas en el mismo orden.

**Validates: Requirements 4.2**

### Property 7: Clasificación de filas del CSV

*Para toda* mezcla de filas válidas, inválidas y repetidas, y todo conjunto de matrículas ya inscritas: (a) inscritas + rechazadas = filas de datos; (b) las inscritas son exactamente las filas válidas cuya matrícula no está inscrita ni apareció antes en el archivo; (c) cada rechazada informa su número de línea real y un motivo no vacío.

**Validates: Requirements 4.3, 4.4**

### Property 8: Rechazo completo del CSV

*Para todo* archivo con más de 500 filas de datos o con un encabezado distinto de `matricula,nombre,correo`, el parser lanza `InvalidCsvException` y el servicio no llama al repositorio de inscripciones.

**Validates: Requirements 4.5**

### Property 9: Registro único por alumno y sesión

*Para toda* secuencia de n ≥ 1 intentos válidos de la misma matrícula en la misma Sesión_Clase, con un repositorio en memoria que respeta la condición `attribute_not_exists`, existe exactamente un Registro_Asistencia, su estado y hora son los del primer intento, y los intentos 2..n terminan en `ConflictException`.

**Validates: Requirements 6.7**

### Property 10: Límite de intentos por dispositivo e IP

*Para toda* secuencia de n intentos dentro de un mismo minuto, si todos usan el mismo Id_Dispositivo se permiten exactamente los primeros `min(n, 10)`, y si usan la misma IP con dispositivos distintos se permiten exactamente los primeros `min(n, 300)`; los demás terminan en `RateLimitExceededException` y los intentos en el minuto siguiente vuelven a permitirse.

**Validates: Requirements 6.9**

### Property 11: Derivación de ausencias

*Para todo* conjunto de alumnos inscritos y de registros de una sesión cerrada, la lista resultante tiene exactamente una fila por alumno inscrito, los alumnos con registro conservan su estado, y los alumnos sin registro tienen estado AUSENTE.

**Validates: Requirements 5.9, 7.1**

### Property 12: Cálculo de porcentajes

*Para todo* conjunto de inscritos, sesiones cerradas (al menos una) y registros: los totales por estado de cada alumno suman el número de sesiones cerradas; su Porcentaje_Asistencia es (PRESENTE + RETARDO + JUSTIFICADO) / sesiones × 100 redondeado a un decimal y está en [0, 100]; y el porcentaje del grupo es el promedio de los porcentajes de los alumnos, redondeado a un decimal.

**Validates: Requirements 8.1, 8.2**

### Property 13: Invariancia del filtro por fechas

*Para todo* conjunto de sesiones y rango [from, to], agregar sesiones con inicio fuera del rango (y sus registros) no cambia el resumen calculado para ese rango.

**Validates: Requirements 8.3**

### Property 14: Aislamiento entre profesores

*Para todo* conjunto de grupos creados por varios profesores en un repositorio en memoria, `GroupService.list(p)` devuelve exactamente los grupos de `p`, y cualquier consulta, modificación o eliminación de un grupo ajeno lanza `ResourceNotFoundException` sin modificar datos.

**Validates: Requirements 2.2, 2.5**

### Property 15: Orden de alumnos

*Para toda* lista de inscripciones, `StudentService.list` devuelve una permutación de la entrada ordenada por nombre con `Collator` en español (sin distinguir acentos ni mayúsculas).

**Validates: Requirements 3.4**

### Property 16: Round trip del reporte XLSX

*Para todo* `AttendanceSummary` generado, leer con Apache POI el XLSX producido por `XlsxReportWriter` devuelve los datos del encabezado, una fila por alumno con matrícula, nombre, totales y porcentaje iguales al resumen, y una hoja de detalle con el estado de cada alumno en cada sesión.

**Validates: Requirements 9.2, 9.3**

### Property 17: Enmascaramiento de datos sensibles

*Para toda* cadena que contenga correos, Token_QR, Id_Dispositivo o matrículas generadas en posiciones arbitrarias, la salida de `SensitiveDataMasker` no contiene ninguno de esos valores completos y conserva intacto el texto restante.

**Validates: Requirements 11.3**

### Property 18: Una matrícula por dispositivo y sesión

*Para toda* secuencia de intentos válidos (Id_Dispositivo, matrícula) en una misma Sesión_Clase, con un repositorio en memoria que aplica la transacción condicional: cada Id_Dispositivo tiene como máximo un Registro_Asistencia aceptado, cada matrícula tiene como máximo uno, cada intento rechazado por usar un Id_Dispositivo con otra matrícula termina en `DeviceAlreadyUsedException`, y `blockedAttempts` es igual al número de esos rechazos. Además, repetir la misma secuencia en otra Sesión_Clase produce el mismo resultado de forma independiente.

**Validates: Requirements 6.13, 6.15, 7.1**
