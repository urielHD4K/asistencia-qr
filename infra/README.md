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

## Secretos

El repositorio no contiene secretos. La clave HMAC para firmar los QR vive en SSM Parameter Store (SecureString) y la crea `scripts/deploy` si no existe. Las credenciales de AWS vienen del perfil local o del entorno, nunca de estos archivos.
