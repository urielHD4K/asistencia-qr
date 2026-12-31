[![backend](https://github.com/urielHD4K/asistencia-qr/actions/workflows/backend.yml/badge.svg)](https://github.com/urielHD4K/asistencia-qr/actions/workflows/backend.yml) [![frontend](https://github.com/urielHD4K/asistencia-qr/actions/workflows/frontend.yml/badge.svg)](https://github.com/urielHD4K/asistencia-qr/actions/workflows/frontend.yml) [![security](https://github.com/urielHD4K/asistencia-qr/actions/workflows/security.yml/badge.svg)](https://github.com/urielHD4K/asistencia-qr/actions/workflows/security.yml)

# AsistenciaQR

Sistema serverless de control de asistencia: el profesor proyecta un QR que cambia cada 30 segundos y los alumnos lo escanean con su celular para registrarse. Java 21, Spring Boot 3, AWS Lambda, DynamoDB, Cognito y SAM.

- **Demo en vivo:** <https://djfle57ngcj9f.cloudfront.net>
- **API:** `https://j7igc66r2a.execute-api.us-east-1.amazonaws.com` (las rutas viven bajo `/api/v1`). El resto de rutas requiere iniciar sesión: sin token responden 401.
- [Estado de la API](https://j7igc66r2a.execute-api.us-east-1.amazonaws.com/api/v1/public/health)
- [Documentación de la API (OpenAPI)](docs/api/openapi.yaml) ([verla renderizada](https://editor.swagger.io/?url=https://raw.githubusercontent.com/urielHD4K/asistencia-qr/main/docs/api/openapi.yaml), disponible tras subir los cambios a `main`)

Es un ambiente de demostración (`dev`). Para crear una cuenta de profesor hay que verificar el correo con el código que envía Cognito. Los datos pueden borrarse sin aviso.

## Capturas

![Flujo completo: login, grupos, QR en vivo, registro del alumno, confirmación y dashboard](docs/images/demo.gif)

| Pantalla | Escritorio | Móvil |
|---|---|---|
| Grupos | ![Grupos en escritorio](docs/images/groups-desktop.png) | ![Grupos en móvil](docs/images/groups-mobile.png) |
| Detalle del grupo | ![Detalle en escritorio](docs/images/group-detail-desktop.png) | ![Detalle en móvil](docs/images/group-detail-mobile.png) |
| QR en vivo | ![QR en vivo en escritorio](docs/images/live-desktop.png) | ![QR en vivo en móvil](docs/images/live-mobile.png) |
| Dashboard | ![Dashboard en escritorio](docs/images/dashboard-desktop.png) | ![Dashboard en móvil](docs/images/dashboard-mobile.png) |
| Registro del alumno | ![Registro en escritorio](docs/images/register-desktop.png) | ![Registro en móvil](docs/images/register-mobile.png) |
| Confirmación | ![Confirmación en escritorio](docs/images/register-done-desktop.png) | ![Confirmación en móvil](docs/images/register-done-mobile.png) |
| Modo oscuro | ![QR en vivo en modo oscuro](docs/images/live-desktop-dark.png) | ![Confirmación en modo oscuro](docs/images/register-done-mobile-dark.png) |

## Qué hace

- **Profesores** (cuenta en Cognito): crean grupos, dan de alta alumnos uno por uno o con un CSV de hasta 500 filas, inician sesiones de clase con duración y umbral de retardo, y proyectan el QR.
- **Alumnos** (sin cuenta): escanean el QR, escriben su matrícula y quedan como PRESENTE o RETARDO según el minuto en que llegan.
- **Seguimiento:** lista de asistentes en vivo, ausencias calculadas al cerrar la sesión, corrección manual (por ejemplo, JUSTIFICADO), historial paginado y dashboard con porcentajes por alumno y por grupo, con resaltado por debajo del 80 %.
- **Reportes** en PDF y XLSX por rango de fechas, descargados con URL prefirmada de S3.
- **Privacidad:** aviso de privacidad y anonimización de un alumno a petición.

### QR rotativo y candado por dispositivo

1. Cada 25 s la pantalla del profesor pide un token nuevo. El token es `base64url(payload).base64url(HMAC-SHA256)`, con sesión, grupo, inicio y expiración a 30 s. La clave vive en SSM Parameter Store y la verificación no lee la base de datos. Una foto del QR enviada por chat deja de servir en medio minuto.
2. La página del alumno genera un `Id_Dispositivo` con `crypto.randomUUID()` y lo guarda en `localStorage`.
3. El registro es una transacción condicional de DynamoDB: escribe el registro de asistencia y un candado `DEVICE#sha256(deviceId)` en la sesión, ambos con `attribute_not_exists`. Una matrícula solo se registra una vez por sesión y un dispositivo solo registra una matrícula. Si alguien intenta registrar a un compañero desde su celular, recibe `409 DEVICE_ALREADY_USED` y el profesor ve el contador de intentos bloqueados.
4. Un límite de 10 intentos por minuto por dispositivo y 300 por IP frena la fuerza bruta de matrículas.

## Arquitectura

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
        APIGW[API Gateway HTTP API<br/>JWT authorizer, OPTIONS sin autorizador<br/>throttling 20 rps / ráfaga 50]
        L[Lambda Java 21 arm64<br/>Spring Boot 3 + SnapStart<br/>rate limit por dispositivo e IP]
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

API Gateway responde los preflight `OPTIONS` con su propia configuración CORS, sin token y sin invocar la Lambda. Las rutas `/api/v1/public/**` no llevan autorizador; el resto exige el ID token de Cognito.

### Registro de asistencia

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
    API->>DB: UpdateItem ADD count (RATE#DEV, luego RATE#IP)
    API->>API: verifica firma y expiración
    API->>DB: GetItem SESSION y ENROLLMENT
    API->>DB: TransactWrite ATTENDANCE + DEVICE con attribute_not_exists
    alt dispositivo ya usado con otra matrícula
        API->>DB: UpdateItem SESSION ADD blockedAttempts 1
        API-->>Al: 409 DEVICE_ALREADY_USED
    else ok
        API-->>Al: 201 PRESENTE o RETARDO
    end
```

El contrato completo de la API está en [docs/api/openapi.yaml](docs/api/openapi.yaml).

## Tecnologías

| Capa | Tecnología |
|---|---|
| Backend | Java 21, Spring Boot 3, `aws-serverless-java-container`, MapStruct, Jakarta Validation |
| Datos | DynamoDB (Enhanced Client, single-table, GSI y TTL), S3 |
| Utilidades | ZXing (QR), Apache Commons CSV, OpenPDF, Apache POI, logstash-logback-encoder |
| Autenticación | Amazon Cognito, autorizador JWT de API Gateway, Amplify Auth en el frontend |
| Frontend | React 19, Vite, TypeScript, React Query, Recharts |
| Infraestructura | AWS SAM, Lambda arm64 con SnapStart, HTTP API, CloudFront con OAC, SSM, CloudWatch, SNS, AWS Budgets |
| Pruebas | JUnit 5, Mockito, AssertJ, jqwik, Testcontainers, ArchUnit, JaCoCo, Vitest, React Testing Library |
| CI/CD | GitHub Actions, OIDC hacia AWS, Gitleaks, OWASP Dependency-Check, `npm audit` |
| Local | Docker Compose con DynamoDB Local y Adobe S3Mock |

## Estructura del repositorio

```text
backend/            Spring Boot (config, controller, service, repository, mapper, domain, dto, exception, util)
frontend/           React + Vite + TypeScript
infra/              template.yaml de SAM, samconfig.toml, parámetros por ambiente, rol OIDC de GitHub
scripts/            deploy, destroy, smoke-test y seed-local (PowerShell y Bash)
docs/adr/           Registros de decisiones de arquitectura
docs/api/           Contrato OpenAPI
docs/images/        Capturas y GIF
.github/workflows/  backend, frontend, security y deploy
docker-compose.yml  DynamoDB Local, S3Mock y backend con perfil local
```

## Decisiones de arquitectura

| ADR | Decisión |
|---|---|
| [0001](docs/adr/0001-monolithic-spring-boot-lambda.md) | Una sola Lambda con Spring Boot y SnapStart: un artefacto y desarrollo local igual a un Spring Boot normal. |
| [0002](docs/adr/0002-dynamodb-single-table.md) | DynamoDB single-table diseñada a partir de los patrones de acceso. |
| [0003](docs/adr/0003-rotating-hmac-qr-token.md) | Token QR rotativo firmado con HMAC, sin estado en la base. |
| [0004](docs/adr/0004-student-identification-by-id.md) | Alumno sin cuenta, identificado por matrícula. |
| [0005](docs/adr/0005-api-gateway-jwt-authorizer.md) | Autorizador JWT de API Gateway: las peticiones sin token no invocan la Lambda. |
| [0006](docs/adr/0006-derived-absences.md) | Ausencias derivadas al leer, sin procesos programados. |
| [0007](docs/adr/0007-react-vite-frontend.md) | Frontend con React + Vite servido desde S3 y CloudFront. |
| [0008](docs/adr/0008-synchronous-reports.md) | Reportes síncronos con OpenPDF y Apache POI. |
| [0009](docs/adr/0009-local-development-stack.md) | Desarrollo local con DynamoDB Local y S3Mock, sin LocalStack. |
| [0010](docs/adr/0010-one-student-per-device-per-session.md) | Una matrícula por dispositivo y sesión. |
| [0011](docs/adr/0011-rate-limit-per-device-with-ip-ceiling.md) | Límite de intentos por dispositivo con techo por IP. |

**Por qué single-table.** Todos los accesos parten de una entidad dueña conocida (profesor, grupo, sesión o alumno), y las escrituras críticas necesitan transacciones entre entidades: grupo con candado de nombre, sesión con candado de sesión abierta, asistencia con candado de dispositivo. Con una tabla, cada pantalla se resuelve en una o dos consultas y SAM declara un solo recurso con un solo permiso IAM. El costo es un modelo menos obvio de leer, que se mitiga con prefijos explícitos y la tabla de patrones de acceso del [ADR 0002](docs/adr/0002-dynamodb-single-table.md).

**Por qué React.** El panel necesita ruteo, sesión de Cognito, formularios y gráficas. Con React, Amplify Auth y Recharts eso es poco código propio. La página pública del alumno es una ruta cargada aparte que no descarga el panel ni Recharts: unos 110 KB gzip de HTML, JS y CSS, pensando en celulares con mala señal.

## Calidad

- **Backend:** 242 pruebas unitarias y 33 de integración con Testcontainers (DynamoDB Local y S3Mock): transacciones, escrituras condicionales concurrentes, cascada, anonimización, paginación y URLs prefirmadas.
- **Propiedades:** las 18 propiedades del diseño, en 22 pruebas jqwik de 100 a 300 intentos cada una: round trip e integridad del token, clasificación por tiempo, parser CSV, registro único, rate limit, cálculo de porcentajes, aislamiento entre profesores, enmascaramiento de logs y una matrícula por dispositivo.
- **Cobertura (JaCoCo):** `service` 99 % de instrucciones y 98 % de líneas; `util` 97 % de instrucciones y 95 % de líneas. El build falla por debajo de 80 % de líneas.
- **Estilo y arquitectura:** Spotless y Checkstyle en el build; ArchUnit verifica que los controllers solo usen services, que solo `repository` importe el SDK de DynamoDB y que `service` no dependa de HTTP ni servlets.
- **Frontend:** 60 pruebas con Vitest + React Testing Library, ESLint y Prettier.
- **CI:** [backend.yml](.github/workflows/backend.yml) (build, pruebas, cobertura), [frontend.yml](.github/workflows/frontend.yml) (lint, pruebas, build), [security.yml](.github/workflows/security.yml) (Gitleaks, OWASP Dependency-Check con CVSS ≥ 7, `npm audit`) y `deploy.yml` (manual, con OIDC).

## Ejecutar en local

Requisitos: Docker, Node 22 y, para compilar fuera de Docker, Java 21 con Maven.

`docker compose up -d --build` levanta DynamoDB Local (8000), S3Mock (9090) y el backend (8080, perfil `local`). En el perfil `local` no hay Cognito: el usuario se toma de la cabecera `X-Debug-User`. Variables relevantes:

- `APP_S3_ENDPOINT`: endpoint de S3 que usa el backend (dentro de compose, `http://s3mock:9090`).
- `APP_S3_PUBLIC_ENDPOINT`: endpoint con el que se firman las URL prefirmadas. Debe ser accesible desde el navegador/host (`http://localhost:9090`), porque `s3mock` solo resuelve dentro de la red de compose. Vacío usa `APP_S3_ENDPOINT`; en AWS se deja vacío.

PowerShell:

```powershell
docker compose up -d --build
./scripts/seed-local.ps1          # datos de ejemplo para el usuario teacher-demo
cd frontend; npm ci; npm run dev  # http://localhost:5173
```

Bash:

```bash
docker compose up -d --build
./scripts/seed-local.sh
cd frontend && npm ci && npm run dev
```

En `/login` escribe `teacher-demo` como usuario de prueba (no pide contraseña).

## Desplegar en AWS

Requisitos: cuenta de AWS, AWS CLI v2, SAM CLI, Java 21, Maven y Node 22. Región `us-east-1`.

```powershell
aws login                                  # o: aws sso login --profile asistenciaqr
./scripts/deploy.ps1 dev -AlertEmail tu@correo.com
./scripts/smoke-test.ps1 dev               # flujo profesor → QR → alumno contra el ambiente
```

En Bash: `ALERT_EMAIL=tu@correo.com scripts/deploy.sh dev` y `scripts/smoke-test.sh dev`. `deploy` crea la clave HMAC en SSM si no existe, compila, ejecuta `sam deploy`, construye el frontend con las salidas del stack y lo sube a S3 invalidando CloudFront. Acepta `-DryRun` para ver los pasos sin ejecutarlos. Confirma la suscripción de SNS que llega al correo para recibir alertas.

También se puede desplegar desde GitHub Actions sin llaves guardadas, con OIDC y un rol limitado a recursos `asistenciaqr-*`. Los pasos están en [infra/README.md](infra/README.md#despliegue-desde-github).

## Costos estimados

Con tráfico de demo (menos de 10 000 peticiones al mes) el costo esperado es de 0 a 0.10 USD mensuales.

| Servicio | Capa gratuita relevante | Costo esperado (demo) |
|---|---|---|
| [Lambda](https://aws.amazon.com/lambda/pricing/) | 1 millón de peticiones y 400 000 GB-s al mes, permanente | 0 USD |
| [API Gateway HTTP API](https://aws.amazon.com/api-gateway/pricing/) | 1 millón de llamadas al mes durante 12 meses | 0 USD; después ~1 USD por millón |
| [DynamoDB](https://aws.amazon.com/dynamodb/pricing/) bajo demanda | 25 GB de almacenamiento | 0 USD |
| [CloudFront](https://aws.amazon.com/cloudfront/pricing/) | 1 TB de transferencia y 10 millones de peticiones al mes | 0 USD |
| [Cognito](https://aws.amazon.com/cognito/pricing/) | 10 000 usuarios activos mensuales en el nivel Lite (el que usa el User Pool) | 0 USD |
| S3, SSM Parameter Store estándar, CloudWatch (7 días de retención), SNS | Capas gratuitas | 0 a 0.10 USD |

Las cifras se tomaron de las páginas oficiales enlazadas; revísalas antes de desplegar porque AWS las cambia.

**Qué se evitó:** NAT Gateway (la Lambda no está en una VPC), RDS, una clave KMS propia (se usa la administrada `aws/ssm` y SSE-S3) y Secrets Manager (un SecureString estándar de Parameter Store no cuesta).

**Protecciones de costo:** throttling de 20 peticiones/s con ráfaga de 50 en API Gateway, autorizador JWT que rechaza sin invocar la Lambda, límite de intentos por dispositivo e IP, y un AWS Budget de 1 USD que avisa por correo al 80 % y al 100 %.

## Destruir todo

```powershell
./scripts/destroy.ps1 dev -DryRun   # imprime los pasos
./scripts/destroy.ps1 dev           # pide escribir "asistenciaqr-dev" para confirmar
```

Vacía los buckets (incluidas versiones), borra el stack de CloudFormation (Lambda, API, tabla, Cognito, CloudFront, alarmas y el Budget), el parámetro SSM `/asistenciaqr/dev/qr-signing-key` y los LogGroups restantes, y verifica que no quede ningún recurso etiquetado. En `prod` la tabla, el bucket web y el User Pool se conservan salvo que se pase `-IncludeRetained`. Detalle en [infra/README.md](infra/README.md#destruir-todo).

## Seguridad y privacidad

- Rol de la Lambda con mínimo privilegio: acciones explícitas sobre la tabla, los prefijos `csv/*` y `reports/*` y un solo parámetro SSM.
- Buckets privados con Block Public Access; el bucket web solo acepta el OAC de CloudFront. Todo por HTTPS.
- Cifrado en reposo: DynamoDB con clave administrada por AWS, S3 con SSE-S3, clave HMAC como SecureString.
- Logs JSON con datos sensibles enmascarados (correos, tokens, UUID de dispositivo y matrículas).
- IP e `Id_Dispositivo` se guardan solo como hash SHA-256 y con TTL; los candados expiran un día después de la sesión.
- Aviso de privacidad público y anonimización de alumnos. Sin secretos en el repositorio; Gitleaks lo revisa en CI.

## Aprendizajes

- **El jar sombreado perdía `spring.factories`.** El `AppendingTransformer` de maven-shade concatenaba los `META-INF/spring.factories` de cada dependencia; las claves quedaban duplicadas, ganaba la última y se perdía `ConfigDataEnvironmentPostProcessor`. Sin él no se cargaba `application.yml` y la Lambda fallaba al iniciar, aunque en local funcionaba. Se resolvió con `PropertiesMergingResourceTransformer` de Spring Boot.
- **El autorizador JWT rechazaba el preflight CORS.** La ruta `ANY /api/v1/{proxy+}` también atrapaba `OPTIONS`, y el navegador no manda token en el preflight, así que recibía 401. Una ruta `OPTIONS` explícita sin autorizador deja que API Gateway responda con su configuración CORS.
- **El arranque de Lambda volcaba credenciales en los logs.** `AwsSpringWebRuntimeInitializer` imprimía en nivel INFO todas las variables de entorno, incluidas `AWS_CONTAINER_AUTHORIZATION_TOKEN` y `AWS_LAMBDA_METADATA_TOKEN`. Se subió ese logger a WARN. Después se agregó el request ID de Lambda a cada línea de log y se ajustó el enmascarador para no ocultarlo y sí ocultar la IP del cliente.
- **Un límite bajo por IP bloquearía a un salón entero.** Los alumnos de un salón suelen salir a internet por la misma IP (NAT), así que 10 intentos por minuto por IP no alcanzan. Se cambió a 10 por dispositivo con un techo de 300 por IP, y la prueba de concurrencia ahora registra a 100 alumnos desde una sola IP (ADR 0011).
- **SnapStart evita la inicialización de Spring en cada arranque en frío.** En CloudWatch, la inicialización completa tarda 11 a 12 s y la restauración del snapshot 0.5 a 1.7 s. La clave HMAC se lee de SSM durante la inicialización, así queda dentro del snapshot.
- **Single-table obliga a empezar por los patrones de acceso.** Listar las consultas antes de las entidades dio claves que resuelven cada pantalla en una o dos llamadas.
- **Las transacciones condicionales resuelven la concurrencia sin bloqueos.** `attribute_not_exists` en un `TransactWrite` garantiza un registro por alumno y por dispositivo aunque lleguen 100 peticiones simultáneas.

## Próximos pasos

- Pruebas de carga con k6 documentadas contra `dev`.
- Dominio propio con certificado de ACM.
- Exportar asistencia a plataformas escolares (CSV compatible con Moodle).

## Autor y licencia

Uriel Hernández, Ingeniero en Computación, AWS Certified Cloud Practitioner. GitHub: [@urielHD4K](https://github.com/urielHD4K).

Licencia [MIT](LICENSE).
