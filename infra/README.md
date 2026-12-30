# Infraestructura (AWS SAM)

## Archivos

- `template.yaml`: plantilla SAM con todos los recursos (DynamoDB, S3, Cognito, Lambda, API, CloudFront, alarmas).
- `samconfig.toml`: opciones de `sam build`/`sam deploy` por ambiente (`dev` y `prod`): nombre del stack, región `us-east-1`, capacidades IAM, bucket de artefactos automático (`resolve_s3`), etiquetas `project`/`environment` y `Environment=<env>`. En `prod` se pide confirmar el changeset; en `dev` no.
- `params/dev.json` y `params/prod.json`: parámetros no secretos por ambiente que leen los scripts de `scripts/deploy`.

## Elegir ambiente

```powershell
sam build --config-env dev
sam deploy --config-env dev --parameter-overrides Environment=dev AlertEmail=tu@correo.com
```

Para producción usa `--config-env prod` y `Environment=prod`. Al pasar `--parameter-overrides` en la línea de comandos se reemplaza el valor de `samconfig.toml`, por eso hay que repetir `Environment`.

## Formato de `params/*.json`

Objeto simple `{ "Clave": "valor" }`. Los scripts de despliegue lo convierten a `Clave=valor` para `--parameter-overrides` y omiten los valores vacíos. El correo de alertas se añade desde la variable de entorno `ALERT_EMAIL` (o un argumento del script).

## Parámetros de la plantilla

| Parámetro | Dónde se define | Descripción |
|---|---|---|
| `Environment` | `samconfig.toml` y `params/*.json` | `dev` o `prod`. |
| `AlertEmail` | Línea de comandos o `ALERT_EMAIL` | Correo que recibe las alarmas. No se guarda en el repositorio. |
| `FrontendOriginOverride` | `params/*.json` (vacío por defecto) | Origen extra permitido por CORS, p. ej. `http://localhost:5173` en desarrollo. |

Consulta `template.yaml` para la lista vigente; pueden añadirse parámetros (por ejemplo de Cognito).

## Salidas y variables del frontend

Tras el despliegue, `aws cloudformation describe-stacks --stack-name <stack> --query "Stacks[0].Outputs"` muestra las salidas. Se copian a `frontend/.env.production` así:

| Salida | Variable del frontend |
|---|---|
| `ApiUrl` | `VITE_API_URL` (sin barra final; el cliente añade `/api/v1/...`) |
| `UserPoolId` | `VITE_COGNITO_USER_POOL_ID` |
| `UserPoolClientId` | `VITE_COGNITO_CLIENT_ID` |

Otras salidas: `UserPoolIssuer` (issuer del autorizador JWT), `FrontendUrl`, `FrontendBucketName`, `DistributionId`, `FilesBucketName`, `TableName`, `FunctionName`, `FunctionAliasArn`.

## HTTP API

- Autorizador JWT de Cognito por defecto en `ANY /api/v1/{proxy+}`; `ANY /api/v1/public/{proxy+}` no lleva autorizador (gana la ruta más específica). El frontend envía el ID token en `Authorization`.
- CORS lo resuelve API Gateway (`CorsConfiguration`): responde los preflight `OPTIONS` sin token y sin invocar la Lambda, y reemplaza las cabeceras CORS de la respuesta, así que el `CorsConfig` de Spring no las duplica (se mantiene para el perfil `local`).
- Límite de 20 peticiones/s con ráfaga de 50 en el stage `$default`. Logs de acceso JSON (requestId, ip, ruta, estado, latencia) con retención de 7 días.

## Secretos

El repositorio no contiene secretos. La clave HMAC para firmar los QR vive en SSM Parameter Store (SecureString) y la crea `scripts/deploy` si no existe. Las credenciales de AWS vienen del perfil local o del entorno, nunca de estos archivos.

## Destruir todo

`scripts/destroy.ps1` (Windows) y `scripts/destroy.sh` (bash) borran un ambiente completo en `us-east-1`:

```powershell
./scripts/destroy.ps1 -DryRun            # dev; solo imprime los pasos
./scripts/destroy.ps1 dev                # pide escribir "asistenciaqr-dev" para confirmar
./scripts/destroy.ps1 prod -IncludeRetained -Force
```

En bash: `scripts/destroy.sh [dev|prod] [--force] [--dry-run] [--include-retained]`.

Pasos: lee los outputs del stack, vacía los buckets (incluidas versiones), ejecuta `aws cloudformation delete-stack` + `wait`, borra el parámetro SSM `/asistenciaqr/<env>/qr-signing-key` y los LogGroups que queden, y verifica con `describe-stacks` y `resourcegroupstaggingapi get-resources` que no quede nada. El Budget forma parte del stack y se borra con él; al terminar se detienen los costos. Si el stack ya no existe, el script limpia SSM y logs y termina bien.

En **prod** la tabla, el bucket web y el User Pool (con DeletionProtection) tienen `DeletionPolicy: Retain` y se conservan. Sin `-IncludeRetained` el script imprime los comandos para borrarlos a mano. Con `-IncludeRetained` desactiva la protección del User Pool y lo borra, borra la tabla y vacía y borra el bucket web. Esto elimina todos los datos y cuentas.
## Despliegue desde GitHub

El workflow `.github/workflows/deploy.yml` despliega desde GitHub sin guardar claves de AWS: GitHub pide credenciales temporales a AWS (OIDC) asumiendo el rol `asistenciaqr-github-deploy`. Solo se ejecuta a mano (pestaña **Actions** → **deploy** → **Run workflow**, eliges `dev` o `prod`).

### 1. Ver si ya existe el proveedor OIDC de GitHub en tu cuenta

Solo puede haber uno por cuenta:
```bash
aws iam list-open-id-connect-providers --profile asistenciaqr
```
Si aparece un ARN que termina en `oidc-provider/token.actions.githubusercontent.com`, ya existe: cópialo para el paso 2.

### 2. Crear el rol (una sola vez)

Si **no** existe el proveedor:
```bash
aws cloudformation deploy --template-file infra/github-oidc.yaml --stack-name asistenciaqr-github-oidc --capabilities CAPABILITY_NAMED_IAM --profile asistenciaqr
```
Si **ya** existe, añade al final:
```bash
--parameter-overrides ExistingOidcProviderArn=arn:aws:iam::<cuenta>:oidc-provider/token.actions.githubusercontent.com
```
Luego obtén el ARN del rol:
```bash
aws cloudformation describe-stacks --stack-name asistenciaqr-github-oidc --query "Stacks[0].Outputs" --profile asistenciaqr
```
El rol solo lo pueden usar jobs de `urielHD4K/asistencia-qr` que corran en los Environments `dev` o `prod`. Sus permisos se limitan a recursos con nombre `asistenciaqr-*` (más el bucket de artefactos de SAM); en `infra/github-oidc.yaml` se explica qué acciones no admiten restricción por recurso.

### 3. Configurar GitHub

1. **Settings → Environments → New environment**: crea `dev` y `prod`.
2. En `prod` activa **Required reviewers** y agrégate: cada despliegue a prod esperará tu aprobación.
3. **Settings → Secrets and variables → Actions → pestaña Variables** (no son secretos), crea:
   - `AWS_DEPLOY_ROLE_ARN`: el `DeployRoleArn` del paso 2.
   - `ALERT_EMAIL`: correo para las alertas de costo y errores.

### Qué hace el workflow

Compila con Java 21/Maven y Node 22, instala SAM y ejecuta `scripts/deploy.sh <env> --yes` (sin preguntas; en CI también basta `CI=true`). En `dev` corre después `scripts/smoke-test.sh`. Dos despliegues al mismo ambiente nunca se cancelan entre sí: el segundo espera.
