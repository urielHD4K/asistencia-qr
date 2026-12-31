<#
.SYNOPSIS
  Prueba de humo posterior al despliegue de Asistencia QR (solo dev).
.DESCRIPTION
  Crea un docente temporal en Cognito, recorre el flujo principal contra el API
  desplegado y limpia siempre (grupo + usuario). Sale con código 1 si algún paso falla.
  El token se obtiene con ADMIN_USER_PASSWORD_AUTH sobre el App Client "smoke",
  que solo existe en dev (output SmokeClientId); el cliente público sigue siendo solo SRP.
.EXAMPLE
  ./scripts/smoke-test.ps1
  ./scripts/smoke-test.ps1 dev -DryRun
#>
[CmdletBinding()]
param(
    [Parameter(Position = 0)]
    [ValidateSet('dev', 'prod')]
    [string]$Environment = 'dev',
    [switch]$DryRun
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
Add-Type -AssemblyName System.Net.Http

$StackName = "asistenciaqr-$Environment"
$Region = if ($env:AWS_REGION) { $env:AWS_REGION } elseif ($env:AWS_DEFAULT_REGION) { $env:AWS_DEFAULT_REGION } else { 'us-east-1' }
$Stamp = (Get-Date).ToUniversalTime().ToString('yyyyMMddHHmmss')
$UserName = "smoke-$Stamp@example.com"
$Steps = @(
    'Frontend GET / -> 200 HTML', 'Crear grupo -> 201', 'Agregar alumno -> 201', 'Iniciar sesión (2 min) -> 201',
    'Pedir QR -> 200', 'GET /public/sessions -> 200', 'POST /public/attendance -> 201', 'Repetir asistencia -> 409',
    'Dashboard -> 200', 'Reporte XLSX -> 201', 'Descargar reporte -> 200', 'Sin token -> 401', 'Preflight CORS -> 200',
    'GET /public/health -> 200 status ok'
)

Write-Host "Ambiente: $Environment | Stack: $StackName | Región: $Region"
if ($Environment -ne 'dev') {
    Write-Host 'La prueba de humo solo corre en dev: el App Client "smoke" no existe en prod.' -ForegroundColor Red
    exit 1
}
if ($DryRun) {
    Write-Host 'MODO DRY-RUN: no se llama a AWS ni al API.' -ForegroundColor Yellow
    Write-Host "  [dry-run] aws cloudformation describe-stacks --stack-name $StackName (ApiUrl, UserPoolId, UserPoolClientId, SmokeClientId, FrontendUrl)"
    Write-Host "  [dry-run] aws cognito-idp admin-create-user --username $UserName --message-action SUPPRESS"
    Write-Host '  [dry-run] aws cognito-idp admin-set-user-password --permanent (contraseña aleatoria, no se imprime)'
    Write-Host '  [dry-run] aws cognito-idp admin-initiate-auth --auth-flow ADMIN_USER_PASSWORD_AUTH --client-id <SmokeClientId>'
    $i = 1; foreach ($s in $Steps) { Write-Host ("  [dry-run] {0,2}. {1}" -f $i, $s); $i++ }
    Write-Host '  [dry-run] Limpieza: DELETE /api/v1/groups/{gid} y aws cognito-idp admin-delete-user'
    exit 0
}

function Invoke-Aws([string[]]$Arguments) {
    $out = & aws @Arguments --region $Region --output json
    if ($LASTEXITCODE -ne 0) { throw "Falló: aws $($Arguments[0..1] -join ' ') (código $LASTEXITCODE)" }
    $text = ($out | Out-String).Trim()
    if ($text) { return $text | ConvertFrom-Json }
}

$Http = [System.Net.Http.HttpClient]::new()
$Http.Timeout = [TimeSpan]::FromSeconds(30)
# Petición HTTP sin lanzar excepción por códigos 4xx/5xx.
function Send-Http {
    param([string]$Method, [string]$Url, $Body = $null, [string]$Token = $null, [hashtable]$Headers = @{})
    $req = [System.Net.Http.HttpRequestMessage]::new([System.Net.Http.HttpMethod]::new($Method), $Url)
    if ($Token) { $req.Headers.TryAddWithoutValidation('Authorization', "Bearer $Token") | Out-Null }
    foreach ($k in $Headers.Keys) { $req.Headers.TryAddWithoutValidation($k, $Headers[$k]) | Out-Null }
    if ($null -ne $Body) {
        $req.Content = [System.Net.Http.StringContent]::new(($Body | ConvertTo-Json -Depth 5 -Compress), [Text.Encoding]::UTF8, 'application/json')
    }
    $res = $Http.SendAsync($req).GetAwaiter().GetResult()
    $text = $res.Content.ReadAsStringAsync().GetAwaiter().GetResult()
    $json = $null
    if ($res.Content.Headers.ContentType -and $res.Content.Headers.ContentType.MediaType -like '*json*' -and $text) {
        try { $json = $text | ConvertFrom-Json } catch { $json = $null }
    }
    [pscustomobject]@{ Status = [int]$res.StatusCode; Text = $text; Json = $json; Response = $res }
}

$Results = [System.Collections.Generic.List[object]]::new()
$script:Failed = $false
function Test-Step {
    param([string]$Name, [scriptblock]$Action)
    try {
        $detail = & $Action
        $Results.Add([pscustomobject]@{ Paso = $Name; Resultado = 'OK'; Detalle = "$detail" })
    } catch {
        $script:Failed = $true
        $Results.Add([pscustomobject]@{ Paso = $Name; Resultado = 'FALLO'; Detalle = $_.Exception.Message })
    }
}
function Assert-Status($r, [int]$Expected) {
    if ($r.Status -ne $Expected) {
        $snippet = if ($r.Text.Length -gt 160) { $r.Text.Substring(0, 160) } else { $r.Text }
        throw "HTTP $($r.Status), se esperaba $Expected. $snippet"
    }
    "HTTP $($r.Status)"
}

# Salidas del stack
$out = @{}
foreach ($o in (Invoke-Aws @('cloudformation', 'describe-stacks', '--stack-name', $StackName, '--query', 'Stacks[0].Outputs'))) { $out[$o.OutputKey] = $o.OutputValue }
foreach ($k in 'ApiUrl', 'UserPoolId', 'UserPoolClientId', 'SmokeClientId', 'FrontendUrl') {
    if (-not $out.ContainsKey($k) -or -not $out[$k]) { throw "Falta la salida '$k' en el stack $StackName." }
}
$Api = "$($out['ApiUrl'])".TrimEnd('/') + '/api/v1'
$Front = "$($out['FrontendUrl'])".TrimEnd('/')
$PoolId = $out['UserPoolId']

# Contraseña aleatoria local (no se imprime): mayúscula, minúscula, dígito y símbolo garantizados.
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$bytes = New-Object byte[] 24
$rng.GetBytes($bytes); $rng.Dispose()
$Password = 'Aa1!' + ([Convert]::ToBase64String($bytes) -replace '[+/=]', 'x')

$userCreated = $false
$gid = $null
$token = $null
try {
    Invoke-Aws @('cognito-idp', 'admin-create-user', '--user-pool-id', $PoolId, '--username', $UserName, '--message-action', 'SUPPRESS',
        '--user-attributes', "Name=email,Value=$UserName", 'Name=email_verified,Value=true') | Out-Null
    $userCreated = $true
    Invoke-Aws @('cognito-idp', 'admin-set-user-password', '--user-pool-id', $PoolId, '--username', $UserName, '--password', $Password, '--permanent') | Out-Null
    $auth = Invoke-Aws @('cognito-idp', 'admin-initiate-auth', '--user-pool-id', $PoolId, '--client-id', $out['SmokeClientId'],
        '--auth-flow', 'ADMIN_USER_PASSWORD_AUTH', '--auth-parameters', "USERNAME=$UserName,PASSWORD=$Password")
    $token = $auth.AuthenticationResult.IdToken
    if (-not $token) { throw 'Cognito no devolvió IdToken.' }
    Write-Host "Usuario temporal: $UserName (token obtenido)"

    Test-Step $Steps[0] {
        $r = Send-Http GET "$Front/"
        Assert-Status $r 200 | Out-Null
        if ($r.Text -notmatch '(?i)<html') { throw 'La respuesta no parece HTML.' }
        'HTTP 200, HTML'
    }
    Test-Step $Steps[1] {
        $r = Send-Http POST "$Api/groups" @{ name = "Smoke $Stamp"; subject = 'Smoke test'; period = '2026-1' } $token
        Assert-Status $r 201 | Out-Null
        $script:gid = $r.Json.id
        if (-not $script:gid) { throw 'Sin id de grupo.' }
        "HTTP 201, gid=$script:gid"
    }
    $matricula = "S$($Stamp.Substring(4))"
    Test-Step $Steps[2] {
        if (-not $gid) { throw 'Sin grupo.' }
        Assert-Status (Send-Http POST "$Api/groups/$gid/students" @{ matricula = $matricula; name = 'Alumno Smoke'; email = "alumno-$Stamp@example.com" } $token) 201
    }
    $sid = $null
    Test-Step $Steps[3] {
        $r = Send-Http POST "$Api/groups/$gid/sessions" @{ durationMinutes = 2; lateThresholdMinutes = 1 } $token
        Assert-Status $r 201 | Out-Null
        $script:sid = $r.Json.id
        "HTTP 201, sid=$script:sid"
    }
    $qrToken = $null
    Test-Step $Steps[4] {
        $r = Send-Http GET "$Api/groups/$gid/sessions/$sid/qr" -Token $token
        Assert-Status $r 200 | Out-Null
        $script:qrToken = $r.Json.token
        if (-not $script:qrToken) { throw 'Sin token QR.' }
        'HTTP 200'
    }
    Test-Step $Steps[5] { Assert-Status (Send-Http GET "$Api/public/sessions?token=$([uri]::EscapeDataString("$qrToken"))") 200 }
    $deviceId = [guid]::NewGuid().ToString()
    $attendance = @{ token = $qrToken; matricula = $matricula; deviceId = $deviceId }
    Test-Step $Steps[6] { Assert-Status (Send-Http POST "$Api/public/attendance" $attendance) 201 }
    Test-Step $Steps[7] { Assert-Status (Send-Http POST "$Api/public/attendance" $attendance) 409 }
    Test-Step $Steps[8] { Assert-Status (Send-Http GET "$Api/groups/$gid/dashboard" -Token $token) 200 }
    $reportUrl = $null
    Test-Step $Steps[9] {
        $r = Send-Http POST "$Api/groups/$gid/reports" @{ format = 'XLSX' } $token
        Assert-Status $r 201 | Out-Null
        $script:reportUrl = $r.Json.url
        'HTTP 201'
    }
    Test-Step $Steps[10] {
        if (-not $reportUrl) { throw 'Sin URL de reporte.' }
        $r = Send-Http GET $reportUrl
        Assert-Status $r 200 | Out-Null
        "HTTP 200, $($r.Response.Content.Headers.ContentLength) bytes"
    }
    Test-Step $Steps[11] { Assert-Status (Send-Http GET "$Api/groups") 401 }
    Test-Step $Steps[12] {
        $r = Send-Http OPTIONS "$Api/groups" -Headers @{ Origin = $Front; 'Access-Control-Request-Method' = 'GET'; 'Access-Control-Request-Headers' = 'authorization' }
        if ($r.Status -ne 200 -and $r.Status -ne 204) { throw "HTTP $($r.Status), se esperaba 200." }
        $allow = $null
        if ($r.Response.Headers.Contains('Access-Control-Allow-Origin')) { $allow = ($r.Response.Headers.GetValues('Access-Control-Allow-Origin') -join ',') }
        if ($allow -ne $Front -and $allow -ne '*') { throw "Access-Control-Allow-Origin='$allow'" }
        "HTTP $($r.Status), origin permitido"
    }
    Test-Step $Steps[13] {
        $r = Send-Http GET "$Api/public/health"
        Assert-Status $r 200 | Out-Null
        if (($r.Text | ConvertFrom-Json).status -ne 'ok') { throw "status distinto de ok: $($r.Text)" }
        "HTTP 200, status ok"
    }
} catch {
    $script:Failed = $true
    $Results.Add([pscustomobject]@{ Paso = 'Preparación'; Resultado = 'FALLO'; Detalle = $_.Exception.Message })
} finally {
    Write-Host "`nLimpieza..."
    if ($gid -and $token) {
        try { $r = Send-Http DELETE "$Api/groups/$gid" -Token $token; Write-Host "  DELETE grupo: HTTP $($r.Status)" }
        catch { Write-Host "  No se pudo borrar el grupo $gid : $($_.Exception.Message)" -ForegroundColor Yellow; $script:Failed = $true }
    }
    if ($userCreated) {
        try { Invoke-Aws @('cognito-idp', 'admin-delete-user', '--user-pool-id', $PoolId, '--username', $UserName) | Out-Null; Write-Host "  Usuario $UserName borrado" }
        catch { Write-Host "  No se pudo borrar el usuario $UserName" -ForegroundColor Yellow; $script:Failed = $true }
    }
    $Password = $null
    $Http.Dispose()
}

$Results | Format-Table -AutoSize -Wrap | Out-Host
if ($script:Failed) { Write-Host 'PRUEBA DE HUMO: FALLÓ' -ForegroundColor Red; exit 1 }
Write-Host 'PRUEBA DE HUMO: OK' -ForegroundColor Green
exit 0
