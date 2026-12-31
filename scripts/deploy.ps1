<#
.SYNOPSIS
  Despliega Asistencia QR en AWS (backend con SAM + frontend en S3/CloudFront).
.EXAMPLE
  ./scripts/deploy.ps1 -Environment dev -AlertEmail tu@correo.com
  ./scripts/deploy.ps1 prod -SkipBuild
  ./scripts/deploy.ps1 dev -DryRun
#>
[CmdletBinding()]
param(
    [Parameter(Position = 0)]
    [ValidateSet('dev', 'prod')]
    [string]$Environment = 'dev',
    [string]$AlertEmail = $env:ALERT_EMAIL,
    [switch]$SkipBuild,
    [switch]$DryRun,
    [switch]$Wait
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$Root = Split-Path -Parent $PSScriptRoot
$InfraDir = Join-Path $Root 'infra'
$BackendDir = Join-Path $Root 'backend'
$FrontendDir = Join-Path $Root 'frontend'
$ParamsFile = Join-Path $InfraDir "params/$Environment.json"
$StackName = "asistenciaqr-$Environment"
$Region = if ($env:AWS_REGION) { $env:AWS_REGION } elseif ($env:AWS_DEFAULT_REGION) { $env:AWS_DEFAULT_REGION } else { 'us-east-1' }
$SsmKeyName = "/asistenciaqr/$Environment/qr-signing-key"

function Write-Step([string]$Message) { Write-Host "`n==> $Message" -ForegroundColor Cyan }
function Write-Info([string]$Message) { Write-Host "    $Message" }

# Ejecuta un comando externo; en DryRun solo lo imprime. Falla si el código de salida no es 0.
function Invoke-Cmd {
    param([string]$Exe, [string[]]$Arguments, [string]$WorkDir = $Root, [switch]$Capture)
    $display = "$Exe $($Arguments -join ' ')"
    if ($DryRun) { Write-Info "[dry-run] ($WorkDir) $display"; return $null }
    Push-Location $WorkDir
    # Ámbito local: el stderr de comandos nativos (avisos de sam/npm) no debe lanzar excepción en PS 5.1;
    # el éxito se decide por $LASTEXITCODE.
    $ErrorActionPreference = 'Continue'
    try {
        if ($Capture) { $out = & $Exe @Arguments } else { & $Exe @Arguments | Out-Host; $out = $null }
        if ($LASTEXITCODE -ne 0) { throw "Falló el comando: $display (código $LASTEXITCODE)" }
        return $out
    } finally { Pop-Location }
}

if ($DryRun) { Write-Host 'MODO DRY-RUN: solo se imprimen los pasos, no se toca AWS ni se compila nada.' -ForegroundColor Yellow }
Write-Host "Ambiente: $Environment | Stack: $StackName | Región: $Region"

# 1. Herramientas e identidad -------------------------------------------------
Write-Step '1/7 Verificando herramientas (aws, sam, java 21, mvn, node) e identidad de AWS'
$tools = @('aws', 'sam', 'node', 'npm')
if (-not $SkipBuild) { $tools += @('java', 'mvn') }
foreach ($t in $tools) {
    if (Get-Command $t -ErrorAction SilentlyContinue) { Write-Info "OK: $t" }
    elseif ($DryRun) { Write-Info "AVISO: no se encontró '$t' (se ignora en dry-run)" }
    else { throw "No se encontró '$t' en el PATH. Instálalo antes de desplegar." }
}
if (-not $SkipBuild -and (Get-Command java -ErrorAction SilentlyContinue)) {
    $javaVersion = (& cmd /c 'java -version 2>&1' | Select-Object -First 1)
    if ($javaVersion -notmatch '"21[."]') {
        if ($DryRun) { Write-Info "AVISO: se requiere Java 21; detectado: $javaVersion" }
        else { throw "Se requiere Java 21; detectado: $javaVersion" }
    } else { Write-Info "OK: $javaVersion" }
}
if ($DryRun) {
    Write-Info '[dry-run] Se omite aws sts get-caller-identity (no se usan credenciales).'
} else {
    $identity = Invoke-Cmd aws @('sts', 'get-caller-identity', '--output', 'json') -Capture | Out-String | ConvertFrom-Json
    Write-Info "Cuenta: $($identity.Account) | Usuario/rol: $($identity.Arn) | Región: $Region"
    if ($Environment -eq 'prod') {
        $answer = Read-Host "Vas a desplegar PRODUCCIÓN en la cuenta $($identity.Account). Escribe 'si' para continuar"
        if ($answer -ne 'si') { throw 'Despliegue cancelado por el usuario.' }
    }
}

# ¿Existe ya el stack? (define si AlertEmail es obligatorio)
$stackExists = $false
if (-not $DryRun) {
    Push-Location $Root
    # En Windows PowerShell 5.1, con 'Stop' el stderr de un comando nativo lanza excepción.
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        & aws cloudformation describe-stacks --stack-name $StackName --region $Region --output json 2>$null | Out-Null
        $stackExists = ($LASTEXITCODE -eq 0)
    } finally { $ErrorActionPreference = $prevEap; Pop-Location }
}
if (-not $AlertEmail -and -not $stackExists) {
    if ($DryRun) { Write-Info 'AVISO: falta -AlertEmail / ALERT_EMAIL (obligatorio en el primer despliegue).' }
    else { throw 'Primer despliegue: indica el correo de alertas con -AlertEmail o la variable ALERT_EMAIL.' }
}

# 2. Clave HMAC en SSM --------------------------------------------------------
Write-Step "2/7 Asegurando la clave HMAC de los QR en SSM ($SsmKeyName)"
if ($DryRun) {
    Write-Info "[dry-run] Si no existe, se crearía como SecureString con 32 bytes aleatorios (no se imprime ni se guarda)."
} else {
    $count = Invoke-Cmd aws @('ssm', 'describe-parameters', '--region', $Region, '--parameter-filters', "Key=Name,Values=$SsmKeyName", '--query', 'length(Parameters)', '--output', 'text') -Capture
    if ([int]("$count".Trim()) -gt 0) {
        Write-Info 'La clave ya existe; no se modifica.'
    } else {
        $bytes = New-Object byte[] 32
        $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
        try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
        $tmp = Join-Path ([System.IO.Path]::GetTempPath()) ("aqr-" + [guid]::NewGuid().ToString('N') + '.txt')
        try {
            # Archivo temporal accesible solo por el usuario actual.
            New-Item -ItemType File -Path $tmp -Force | Out-Null
            if ($env:OS -eq 'Windows_NT') {
                & icacls $tmp /inheritance:r /grant:r "$($env:USERNAME):(R,W)" | Out-Null
            } else { & chmod 600 $tmp }
            [System.IO.File]::WriteAllText($tmp, [Convert]::ToBase64String($bytes))
            Invoke-Cmd aws @('ssm', 'put-parameter', '--region', $Region, '--name', $SsmKeyName, '--type', 'SecureString', '--value', "file://$tmp", '--no-overwrite', '--output', 'text', '--query', 'Version') -Capture | Out-Null
            Write-Info 'Clave creada (valor no mostrado).'
        } finally {
            [Array]::Clear($bytes, 0, $bytes.Length)
            Remove-Item -LiteralPath $tmp -Force -ErrorAction SilentlyContinue
        }
    }
}

# 3. Compilación --------------------------------------------------------------
Write-Step '3/7 Compilando el backend (Maven) y construyendo la plantilla (sam build)'
if ($SkipBuild) {
    Write-Info 'Se omite por -SkipBuild (se usa el último .aws-sam/build).'
} else {
    Invoke-Cmd mvn @('-B', '-DskipTests', 'package') -WorkDir $BackendDir
    Invoke-Cmd sam @('build', '-t', 'template.yaml', '--config-env', $Environment) -WorkDir $InfraDir
}

# 4. sam deploy ---------------------------------------------------------------
Write-Step "4/7 Desplegando el stack $StackName (sam deploy --config-env $Environment)"
$overrides = [System.Collections.Generic.List[string]]::new()
$overrides.Add("Environment=$Environment")
$params = Get-Content -Raw -LiteralPath $ParamsFile | ConvertFrom-Json
foreach ($p in $params.PSObject.Properties) {
    if ($p.Name -eq 'Environment') { continue }
    if ($null -ne $p.Value -and "$($p.Value)" -ne '') { $overrides.Add("$($p.Name)=$($p.Value)") }
}
if ($AlertEmail) { $overrides.Add("AlertEmail=$AlertEmail") }
else { Write-Info 'Sin AlertEmail: se conserva el valor anterior del stack.' }
Invoke-Cmd sam (@('deploy', '--config-env', $Environment, '--parameter-overrides') + $overrides) -WorkDir $InfraDir

# 5. Outputs ------------------------------------------------------------------
Write-Step '5/7 Leyendo las salidas del stack'
$out = @{}
if ($DryRun) {
    Invoke-Cmd aws @('cloudformation', 'describe-stacks', '--stack-name', $StackName, '--region', $Region, '--query', 'Stacks[0].Outputs') | Out-Null
    foreach ($k in 'ApiUrl', 'UserPoolId', 'UserPoolClientId', 'FrontendBucketName', 'DistributionId', 'FrontendUrl') { $out[$k] = "<$k>" }
} else {
    $json = Invoke-Cmd aws @('cloudformation', 'describe-stacks', '--stack-name', $StackName, '--region', $Region, '--query', 'Stacks[0].Outputs', '--output', 'json') -Capture | Out-String | ConvertFrom-Json
    foreach ($o in $json) { $out[$o.OutputKey] = $o.OutputValue }
    foreach ($k in 'ApiUrl', 'UserPoolId', 'UserPoolClientId', 'FrontendBucketName', 'DistributionId', 'FrontendUrl') {
        if (-not $out.ContainsKey($k) -or -not $out[$k]) { throw "Falta la salida '$k' en el stack." }
        Write-Info "$k = $($out[$k])"
    }
}

# 6. Frontend -----------------------------------------------------------------
Write-Step '6/7 Compilando el frontend y subiéndolo a S3'
$viteVars = @{
    VITE_API_URL              = "$($out['ApiUrl'])".TrimEnd('/')
    VITE_AUTH_MODE            = 'cognito'
    VITE_COGNITO_USER_POOL_ID = $out['UserPoolId']
    VITE_COGNITO_CLIENT_ID    = $out['UserPoolClientId']
    VITE_COGNITO_REGION       = $Region
    VITE_PUBLIC_URL           = "$($out['FrontendUrl'])".TrimEnd('/')
}
$bucket = "s3://$($out['FrontendBucketName'])"
if ($DryRun) {
    foreach ($k in $viteVars.Keys) { Write-Info "[dry-run] env $k=$($viteVars[$k])" }
}
$saved = @{}
try {
    if (-not $DryRun) { foreach ($k in $viteVars.Keys) { $saved[$k] = [Environment]::GetEnvironmentVariable($k); Set-Item "env:$k" $viteVars[$k] } }
    if (-not $SkipBuild) {
        Invoke-Cmd npm @('ci') -WorkDir $FrontendDir
    }
    Invoke-Cmd npm @('run', 'build') -WorkDir $FrontendDir
} finally {
    foreach ($k in $saved.Keys) { if ($null -eq $saved[$k]) { Remove-Item "env:$k" -ErrorAction SilentlyContinue } else { Set-Item "env:$k" $saved[$k] } }
}
$dist = Join-Path $FrontendDir 'dist'
Invoke-Cmd aws @('s3', 'sync', $dist, $bucket, '--delete', '--exclude', 'index.html', '--exclude', 'og-image.png', '--exclude', 'favicon.svg', '--cache-control', 'public,max-age=31536000,immutable', '--region', $Region)
Invoke-Cmd aws @('s3', 'cp', (Join-Path $dist 'index.html'), "$bucket/index.html", '--cache-control', 'no-cache', '--content-type', 'text/html; charset=utf-8', '--region', $Region)

# Archivos fuera de /assets/ (sin hash en el nombre) pueden cambiar: caché de 1 día.
Invoke-Cmd aws @('s3', 'cp', (Join-Path $dist 'og-image.png'), "$bucket/og-image.png", '--cache-control', 'public,max-age=86400', '--content-type', 'image/png', '--region', $Region)
Invoke-Cmd aws @('s3', 'cp', (Join-Path $dist 'favicon.svg'), "$bucket/favicon.svg", '--cache-control', 'public,max-age=86400', '--content-type', 'image/svg+xml', '--region', $Region)
# 7. CloudFront ---------------------------------------------------------------
Write-Step '7/7 Invalidando la caché de CloudFront (/index.html y /)'
$invId = Invoke-Cmd aws @('cloudfront', 'create-invalidation', '--distribution-id', $out['DistributionId'], '--paths', '/index.html', '/', '/og-image.png', '/favicon.svg', '--query', 'Invalidation.Id', '--output', 'text') -Capture
if ($Wait) {
    Write-Info 'Esperando a que termine la invalidación...'
    Invoke-Cmd aws @('cloudfront', 'wait', 'invalidation-completed', '--distribution-id', $out['DistributionId'], '--id', "$invId".Trim())
}

Write-Host "`nDespliegue terminado." -ForegroundColor Green
Write-Host "URL de la aplicación: $($out['FrontendUrl'])"
Write-Host 'Recordatorios:'
Write-Host '  - Confirma la suscripción SNS en el correo de alertas (enlace "Confirm subscription").'
Write-Host "  - Crea el primer docente en Cognito, p. ej.: aws cognito-idp admin-create-user --user-pool-id $($out['UserPoolId']) --username correo@dominio.com --region $Region"
