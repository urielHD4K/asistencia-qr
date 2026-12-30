<#
.SYNOPSIS
  Destruye el stack asistenciaqr-<env> y lo que queda fuera de él (SSM, logs).

.DESCRIPTION
  Pasos: lee los outputs del stack, vacía los buckets (incluidas versiones),
  borra el stack (aws cloudformation delete-stack + wait), borra el parámetro
  SSM /asistenciaqr/<env>/qr-signing-key, borra los LogGroups que queden y
  verifica que no queden recursos etiquetados.

  En prod la tabla DynamoDB, el bucket web y el User Pool (DeletionProtection)
  tienen DeletionPolicy Retain y sobreviven al borrado del stack. Con
  -IncludeRetained el script también los borra (desactiva la protección del
  User Pool, borra la tabla y vacía/borra el bucket web). Sin ese flag solo
  imprime los comandos para borrarlos a mano.

  El Budget mensual es parte del stack: se borra con él. Al terminar no quedan
  recursos que generen costo.

  Idempotente: si el stack no existe, limpia SSM y logs y termina con éxito.

.EXAMPLE
  ./scripts/destroy.ps1 -DryRun
  ./scripts/destroy.ps1 dev -Force
  ./scripts/destroy.ps1 prod -IncludeRetained
#>
[CmdletBinding()]
param(
    [Parameter(Position = 0)]
    [ValidateSet('dev', 'prod')]
    [string]$Environment = 'dev',
    [switch]$Force,
    [switch]$DryRun,
    [switch]$IncludeRetained
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$Region = 'us-east-1'
$Stack = "asistenciaqr-$Environment"
$SsmParam = "/asistenciaqr/$Environment/qr-signing-key"
$LogGroups = @(
    "/aws/lambda/asistenciaqr-$Environment-api",
    "/aws/apigateway/asistenciaqr-$Environment-http-api"
)
$IsProd = $Environment -eq 'prod'
$NotFoundPattern = 'does not exist|NotFound|NoSuchBucket|ResourceNotFoundException|ParameterNotFound|UserPoolNotFound|NoSuchEntity'

function Write-Step([string]$msg) { Write-Host "==> $msg" -ForegroundColor Cyan }
function Write-Info([string]$msg) { Write-Host "    $msg" }
function Write-Warn([string]$msg) { Write-Host "AVISO: $msg" -ForegroundColor Yellow }

# Ejecuta aws. Devuelve @{ Ok; Out; NotFound }. Lanza error si falla por otra
# causa que "no existe" (salvo -AllowFail).
function Invoke-Aws {
    param([string[]]$AwsArgs, [switch]$AllowFail)
    $all = @($AwsArgs + @('--region', $Region))
    if ($DryRun) {
        Write-Info "[dry-run] aws $($all -join ' ')"
        return @{ Ok = $true; Out = ''; NotFound = $false }
    }
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $raw = & aws @all 2>&1
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $prev
    }
    $text = ($raw | ForEach-Object { "$_" }) -join "`n"
    if ($code -eq 0) { return @{ Ok = $true; Out = $text; NotFound = $false } }
    if ($text -match $NotFoundPattern) { return @{ Ok = $false; Out = $text; NotFound = $true } }
    if ($AllowFail) { return @{ Ok = $false; Out = $text; NotFound = $false } }
    throw "Falló: aws $($all -join ' ')`n$text"
}

function Clear-Bucket([string]$bucket) {
    if (-not $bucket) { return }
    Write-Step "Vaciando el bucket s3://$bucket (objetos y versiones)"
    if ($DryRun) {
        Write-Info "[dry-run] aws s3api list-object-versions --bucket $bucket ... + delete-objects (repetir hasta vaciar)"
        return
    }
    $head = Invoke-Aws @('s3api', 'head-bucket', '--bucket', $bucket) -AllowFail
    if (-not $head.Ok) { Write-Info "El bucket no existe; nada que vaciar."; return }
    $total = 0
    while ($true) {
        $r = Invoke-Aws @('s3api', 'list-object-versions', '--bucket', $bucket, '--max-keys', '1000', '--output', 'json')
        $page = if ($r.Out) { $r.Out | ConvertFrom-Json } else { $null }
        $objs = @()
        foreach ($prop in 'Versions', 'DeleteMarkers') {
            if ($page -and $page.PSObject.Properties[$prop] -and $page.$prop) {
                $objs += @($page.$prop | ForEach-Object { @{ Key = $_.Key; VersionId = $_.VersionId } })
            }
        }
        if ($objs.Count -eq 0) { break }
        $tmp = New-TemporaryFile
        try {
            $json = @{ Objects = $objs; Quiet = $true } | ConvertTo-Json -Depth 5 -Compress
            [IO.File]::WriteAllText($tmp.FullName, $json, (New-Object Text.UTF8Encoding $false))
            Invoke-Aws @('s3api', 'delete-objects', '--bucket', $bucket, '--delete', "file://$($tmp.FullName)") | Out-Null
        } finally {
            Remove-Item $tmp.FullName -ErrorAction SilentlyContinue
        }
        $total += $objs.Count
    }
    Write-Info "Borrados $total objetos/versiones."
}

function Remove-Bucket([string]$bucket) {
    if (-not $bucket) { return }
    Clear-Bucket $bucket
    Write-Step "Borrando el bucket s3://$bucket"
    $r = Invoke-Aws @('s3api', 'delete-bucket', '--bucket', $bucket)
    if ($r.NotFound) { Write-Info "Ya no existía." }
}

# --- Comprobaciones ----------------------------------------------------------
if (-not $DryRun -and -not (Get-Command aws -ErrorAction SilentlyContinue)) {
    throw "No se encontró la AWS CLI (aws) en el PATH."
}
if ($IncludeRetained -and -not $IsProd) {
    Write-Warn "-IncludeRetained solo aplica a prod; en dev todo se borra con el stack."
}

Write-Host "Destruir el stack $Stack en $Region$(if ($DryRun) { ' (DRY-RUN: no se ejecuta nada)' })" -ForegroundColor Magenta

if ($IsProd) {
    if ($IncludeRetained) {
        Write-Warn "PROD con -IncludeRetained: se BORRARÁN también la tabla asistenciaqr-prod (todos los datos), el bucket web y el User Pool (todas las cuentas). No hay vuelta atrás."
    } else {
        Write-Warn "PROD: la tabla DynamoDB, el bucket web y el User Pool tienen DeletionPolicy Retain y se CONSERVARÁN. Para borrarlos también, usa -IncludeRetained o los comandos que se imprimen al final."
    }
}

# --- Confirmación ------------------------------------------------------------
if (-not $Force -and -not $DryRun) {
    $answer = Read-Host "Escribe el nombre del stack ($Stack) para confirmar"
    if ($answer -ne $Stack) { Write-Host "Cancelado: el nombre no coincide."; exit 1 }
}

# --- 1. Outputs del stack ----------------------------------------------------
Write-Step "Leyendo los outputs del stack $Stack"
$stackExists = $true
$outputs = @{}
if ($DryRun) {
    $outputs = @{ FilesBucketName = '<FilesBucketName>'; FrontendBucketName = '<FrontendBucketName>'; UserPoolId = '<UserPoolId>'; TableName = $Stack }
    Invoke-Aws @('cloudformation', 'describe-stacks', '--stack-name', $Stack) | Out-Null
} else {
    $r = Invoke-Aws @('cloudformation', 'describe-stacks', '--stack-name', $Stack, '--output', 'json')
    if ($r.NotFound) {
        $stackExists = $false
        Write-Info "El stack no existe; se limpiará lo que quede (SSM y logs)."
    } else {
        $s = ($r.Out | ConvertFrom-Json).Stacks[0]
        if ($s.PSObject.Properties['Outputs'] -and $s.Outputs) {
            foreach ($o in $s.Outputs) { $outputs[$o.OutputKey] = $o.OutputValue }
        }
        Write-Info "Estado: $($s.StackStatus)"
        foreach ($k in 'FilesBucketName', 'FrontendBucketName', 'TableName', 'UserPoolId') {
            if ($outputs.ContainsKey($k)) { Write-Info "${k}: $($outputs[$k])" }
        }
    }
}
$filesBucket = $outputs['FilesBucketName']
$webBucket = $outputs['FrontendBucketName']
$userPoolId = $outputs['UserPoolId']
$tableName = if ($outputs['TableName']) { $outputs['TableName'] } else { $Stack }

# --- 2. Vaciar buckets -------------------------------------------------------
if ($stackExists) {
    Clear-Bucket $filesBucket
    if (-not $IsProd -or $IncludeRetained) {
        Clear-Bucket $webBucket
    } elseif ($webBucket) {
        Write-Info "Se conserva el contenido del bucket web $webBucket (Retain en prod)."
    }
}

# --- 3. Borrar el stack (incluye el Budget) ----------------------------------
if ($stackExists) {
    Write-Step "Borrando el stack $Stack (incluye el Budget y las alarmas); puede tardar varios minutos por CloudFront"
    Invoke-Aws @('cloudformation', 'delete-stack', '--stack-name', $Stack) | Out-Null
    Write-Step "Esperando a que termine el borrado"
    $w = Invoke-Aws @('cloudformation', 'wait', 'stack-delete-complete', '--stack-name', $Stack) -AllowFail
    if (-not $w.Ok -and -not $w.NotFound) {
        throw "El borrado del stack falló. Revisa los eventos: aws cloudformation describe-stack-events --stack-name $Stack --region $Region`n$($w.Out)"
    }
    Write-Info "Stack borrado."
}

# --- 4. Recursos retenidos (solo prod) ---------------------------------------
if ($IsProd) {
    if ($IncludeRetained) {
        Write-Step "Borrando recursos retenidos de prod"
        if ($userPoolId) {
            Write-Info "Desactivando la protección de borrado del User Pool $userPoolId"
            $u = Invoke-Aws @('cognito-idp', 'update-user-pool', '--user-pool-id', $userPoolId, '--deletion-protection', 'INACTIVE')
            if (-not $u.NotFound) {
                Invoke-Aws @('cognito-idp', 'delete-user-pool', '--user-pool-id', $userPoolId) | Out-Null
                Write-Info "User Pool borrado."
            } else { Write-Info "El User Pool ya no existía." }
        } else {
            Write-Warn "No se conoce el UserPoolId (el stack ya no existía). Búscalo con: aws cognito-idp list-user-pools --max-results 60 --region $Region"
        }
        Write-Info "Borrando la tabla $tableName"
        $t = Invoke-Aws @('dynamodb', 'delete-table', '--table-name', $tableName)
        if ($t.NotFound) { Write-Info "La tabla ya no existía." }
        else { Invoke-Aws @('dynamodb', 'wait', 'table-not-exists', '--table-name', $tableName) | Out-Null; Write-Info "Tabla borrada." }
        if ($webBucket) { Remove-Bucket $webBucket }
        else { Write-Warn "No se conoce el bucket web (el stack ya no existía). Búscalo con: aws s3 ls | findstr asistenciaqr-prod" }
    } else {
        Write-Step "Recursos conservados en prod (Retain). Para borrarlos a mano:"
        if ($userPoolId) {
            Write-Info "aws cognito-idp update-user-pool --user-pool-id $userPoolId --deletion-protection INACTIVE --region $Region"
            Write-Info "aws cognito-idp delete-user-pool --user-pool-id $userPoolId --region $Region"
        }
        Write-Info "aws dynamodb delete-table --table-name $tableName --region $Region"
        if ($webBucket) {
            Write-Info "aws s3 rm s3://$webBucket --recursive ; aws s3api delete-bucket --bucket $webBucket --region $Region"
        }
        Write-Info "O vuelve a ejecutar: ./scripts/destroy.ps1 prod -IncludeRetained"
    }
}

# --- 5. Parámetro SSM --------------------------------------------------------
Write-Step "Borrando el parámetro SSM $SsmParam"
$p = Invoke-Aws @('ssm', 'delete-parameter', '--name', $SsmParam)
if ($p.NotFound) { Write-Info "No existía." }

# --- 6. LogGroups ------------------------------------------------------------
foreach ($lg in $LogGroups) {
    Write-Step "Borrando el LogGroup $lg si quedó"
    $l = Invoke-Aws @('logs', 'delete-log-group', '--log-group-name', $lg)
    if ($l.NotFound) { Write-Info "No existía." }
}

# --- 7. Verificación ---------------------------------------------------------
Write-Step "Verificando que no queden recursos"
if ($DryRun) {
    Invoke-Aws @('cloudformation', 'describe-stacks', '--stack-name', $Stack) | Out-Null
    Invoke-Aws @('resourcegroupstaggingapi', 'get-resources', '--tag-filters', 'Key=project,Values=asistenciaqr', "Key=environment,Values=$Environment") | Out-Null
    Write-Host "DRY-RUN terminado. No se ejecutó nada." -ForegroundColor Green
    exit 0
}
$ok = $true
$d = Invoke-Aws @('cloudformation', 'describe-stacks', '--stack-name', $Stack) -AllowFail
if ($d.Ok) { $ok = $false; Write-Warn "El stack $Stack todavía existe." }
else { Write-Info "describe-stacks: el stack ya no existe." }

$g = Invoke-Aws @('resourcegroupstaggingapi', 'get-resources', '--tag-filters', 'Key=project,Values=asistenciaqr', "Key=environment,Values=$Environment", '--query', 'ResourceTagMappingList[].ResourceARN', '--output', 'text')
$left = @($g.Out -split '\s+' | Where-Object { $_ -and $_ -ne 'None' })
if ($left.Count -gt 0) {
    $ok = $false
    Write-Warn "Quedan recursos etiquetados (puede ser retención en prod o un retraso de unos minutos del índice de etiquetas):"
    $left | ForEach-Object { Write-Info $_ }
} else {
    Write-Info "get-resources: sin recursos etiquetados project=asistenciaqr environment=$Environment."
}

if ($ok) {
    Write-Host "Listo: $Stack destruido. El Budget se borró con el stack y los costos se detienen." -ForegroundColor Green
} else {
    Write-Host "Terminado con avisos: revisa los recursos listados. Lo que siga existiendo puede generar costos." -ForegroundColor Yellow
}
exit 0
