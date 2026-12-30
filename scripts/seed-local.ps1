<#
.SYNOPSIS
  Carga datos de ejemplo en el entorno local (docker compose up).

.DESCRIPTION
  Contra el backend local (perfil `local`, cabecera X-Debug-User):
    1. Crea dos grupos.
    2. Inscribe alumnos desde scripts/data/students-sample.csv con la URL prefirmada de S3Mock.
    3. Con -History (por defecto), escribe sesiones cerradas en fechas pasadas directamente en
       DynamoDB Local (ClassSession + AttendanceRecord con GSI1/GSI2) y retrasa enrolledAt de las
       inscripciones para que esas sesiones cuenten. La API no permite registrar en el pasado.
    4. Inicia una sesión real por grupo, registra alumnos por el endpoint público, corrige uno a
       JUSTIFICADO y cierra la sesión.
  Si los grupos de ejemplo ya existen, no escribe nada y solo muestra el resumen.
  Para empezar de cero: docker compose down; docker compose up -d --build.

.EXAMPLE
  ./scripts/seed-local.ps1
  ./scripts/seed-local.ps1 -History:$false
#>
[CmdletBinding()]
param(
  [string]$BaseUrl = 'http://localhost:8080',
  [string]$Teacher = 'teacher-demo',
  [string]$DynamoEndpoint = 'http://localhost:8000',
  [string]$Table = 'asistenciaqr-local',
  [bool]$History = $true,
  [int]$HistoryWeeks = 6
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$Root = Split-Path -Parent $PSScriptRoot
$CsvPath = Join-Path $PSScriptRoot 'data/students-sample.csv'
$Utf8 = New-Object System.Text.UTF8Encoding $false
$Headers = @{ 'X-Debug-User' = $Teacher }

$SeedGroups = @(
  @{ name = 'Redes de Computadoras'; subject = 'Redes I'; period = '2026-1'; students = 25 },
  @{ name = 'Programación Web'; subject = 'Desarrollo Web'; period = '2026-1'; students = 15 }
)

function Invoke-Api([string]$Method, [string]$Path, $Body = $null) {
  $params = @{ Method = $Method; Uri = "$BaseUrl$Path"; Headers = $Headers }
  if ($null -ne $Body) {
    $params.Body = $Utf8.GetBytes(($Body | ConvertTo-Json -Depth 5 -Compress))
    $params.ContentType = 'application/json; charset=utf-8'
  }
  Invoke-RestMethod @params
}

function Wait-Backend {
  for ($i = 0; $i -lt 60; $i++) {
    try { Invoke-Api GET '/api/v1/groups' | Out-Null; return } catch { Start-Sleep -Seconds 2 }
  }
  throw "El backend no responde en $BaseUrl. Ejecuta 'docker compose up -d --build' primero."
}

function Read-Students {
  $lines = [IO.File]::ReadAllLines($CsvPath, $Utf8) | Select-Object -Skip 1 | Where-Object { $_ }
  foreach ($line in $lines) {
    $p = $line.Split(',')
    [pscustomobject]@{ matricula = $p[0]; name = $p[1]; email = $p[2] }
  }
}

function Import-Csv-ToGroup([string]$Gid, [int]$Count) {
  $all = [IO.File]::ReadAllLines($CsvPath, $Utf8) | Where-Object { $_ }
  $content = (($all | Select-Object -First ($Count + 1)) -join "`n") + "`n"
  $ticket = Invoke-Api POST "/api/v1/groups/$Gid/imports"
  Invoke-RestMethod -Method PUT -Uri $ticket.uploadUrl -ContentType 'text/csv' `
    -Body $Utf8.GetBytes($content) | Out-Null
  Invoke-Api POST "/api/v1/groups/$Gid/imports/$($ticket.uploadId)/process"
}

function S([string]$v) { @{ S = $v } }
function N([int]$v) { @{ N = "$v" } }
function Iso([datetime]$d) { $d.ToUniversalTime().ToString("yyyy-MM-dd'T'HH:mm:ss'Z'") }

# Estado determinista por alumno y sesión: null = sin registro (AUSENTE derivado).
function Get-SeedStatus([int]$Student, [int]$Session) {
  if (($Student -eq 4 -or $Student -eq 11) -and ($Session % 2 -eq 0)) { return $null }
  $v = ($Student * 7 + $Session * 3) % 10
  switch ($v) {
    0 { return $null }
    1 { return 'LATE' }
    2 { if ($Session % 3 -eq 0) { return 'EXCUSED' } else { return 'PRESENT' } }
    default { return 'PRESENT' }
  }
}

function New-HistoryItems([string]$Gid, [string]$GroupName, [int]$GroupIndex, $Students) {
  $items = New-Object System.Collections.ArrayList
  $today = [datetime]::UtcNow.Date
  $first = $today.AddDays(-7 * $HistoryWeeks).AddHours(15)
  foreach ($st in $Students) {
    # Reescribe la inscripción con una fecha anterior a la primera sesión histórica.
    [void]$items.Add(@{
        PK = S "GROUP#$Gid"; SK = S "STUDENT#$($st.matricula)"
        GSI1PK = S "STUDENT#$($st.matricula)"; GSI1SK = S "GROUP#$Gid"
        gid = S $Gid; matricula = S $st.matricula; name = S $st.name; email = S $st.email
        enrolledAt = S (Iso $first.AddDays(-1))
      })
  }
  for ($s = 0; $s -lt $HistoryWeeks; $s++) {
    $start = $first.AddDays(7 * $s)
    $startIso = Iso $start
    $sid = ('01JSEEDG{0}S{1:D2}' -f $GroupIndex, $s).PadRight(26, '0')
    [void]$items.Add(@{
        PK = S "GROUP#$Gid"; SK = S "SESSION#$startIso#$sid"; sid = S $sid; gid = S $Gid
        groupName = S $GroupName; startedAt = S $startIso; durationMin = N 10; lateMin = N 5
        closedAt = S (Iso $start.AddMinutes(10)); blockedAttempts = N ($s % 3)
      })
    for ($i = 0; $i -lt $Students.Count; $i++) {
      $status = Get-SeedStatus $i $s
      if ($null -eq $status) { continue }
      $m = $Students[$i].matricula
      $offset = if ($status -eq 'LATE') { 360 } else { 30 + $i * 5 }
      $recorded = Iso $start.AddSeconds($offset)
      $manual = $status -eq 'EXCUSED'
      $updated = if ($manual) { Iso $start.AddDays(1) } else { $recorded }
      [void]$items.Add(@{
          PK = S "SESSION#$sid"; SK = S "STUDENT#$m"
          GSI1PK = S "STUDENT#$m"; GSI1SK = S "ATT#$sid"
          GSI2PK = S "GROUP#$Gid"; GSI2SK = S "$startIso#$sid#$m"
          sid = S $sid; gid = S $Gid; matricula = S $m; sessionStartedAt = S $startIso
          status = S $status; recordedAt = S $recorded; manual = @{ BOOL = $manual }
          updatedAt = S $updated
        })
    }
  }
  return , $items
}

function Write-DynamoItems($Items) {
  $dir = Join-Path ([IO.Path]::GetTempPath()) ('aqr-seed-' + [guid]::NewGuid())
  New-Item -ItemType Directory -Path $dir | Out-Null
  try {
    $n = 0
    for ($i = 0; $i -lt $Items.Count; $i += 25) {
      $chunk = @($Items[$i..([Math]::Min($i + 24, $Items.Count - 1))] | ForEach-Object { @{ PutRequest = @{ Item = $_ } } })
      $json = @{ $Table = $chunk } | ConvertTo-Json -Depth 10 -Compress
      [IO.File]::WriteAllText((Join-Path $dir ('batch-{0:D3}.json' -f $n)), $json, $Utf8)
      $n++
    }
    if (Get-Command aws -ErrorAction SilentlyContinue) {
      $env:AWS_ACCESS_KEY_ID = 'local'; $env:AWS_SECRET_ACCESS_KEY = 'local'; $env:AWS_DEFAULT_REGION = 'us-east-1'
      Get-ChildItem $dir -Filter *.json | ForEach-Object {
        aws dynamodb batch-write-item --endpoint-url $DynamoEndpoint --request-items "file://$($_.FullName)" | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "batch-write-item falló con $($_.Name)" }
      }
    } else {
      # Sin AWS CLI en el host: usa la imagen aws-cli del servicio init dentro de la red de compose.
      Push-Location $Root
      # docker escribe avisos en stderr; en PowerShell 5 no deben detener el script.
      $prev = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
      try {
        docker compose run --rm --no-deps -T -v "${dir}:/seed:ro" --entrypoint sh init -c `
          'set -e; for f in /seed/*.json; do aws dynamodb batch-write-item --endpoint-url http://dynamodb-local:8000 --request-items file://$f >/dev/null; done' 2>&1 | Out-Null
        if ($LASTEXITCODE -ne 0) { throw 'docker compose run init falló al escribir en DynamoDB Local' }
      } finally { $ErrorActionPreference = $prev; Pop-Location }
    }
    return $n
  } finally {
    Remove-Item -Recurse -Force $dir
  }
}

function Invoke-LiveSession([string]$Gid, $Students) {
  $session = Invoke-Api POST "/api/v1/groups/$Gid/sessions" @{ durationMinutes = 5; lateThresholdMinutes = 3 }
  $qr = Invoke-Api GET "/api/v1/groups/$Gid/sessions/$($session.id)/qr"
  $registered = 0
  for ($i = 0; $i -lt $Students.Count; $i++) {
    if ($i % 5 -eq 4) { continue } # uno de cada cinco falta
    $body = @{ token = $qr.token; matricula = $Students[$i].matricula; deviceId = [guid]::NewGuid().ToString() }
    $r = Invoke-RestMethod -Method POST -Uri "$BaseUrl/api/v1/public/attendance" `
      -ContentType 'application/json; charset=utf-8' -Body $Utf8.GetBytes(($body | ConvertTo-Json -Compress))
    $registered++
  }
  $excused = $Students[4].matricula
  Invoke-Api PUT "/api/v1/groups/$Gid/sessions/$($session.id)/attendance/$excused" @{ status = 'JUSTIFICADO' } | Out-Null
  Invoke-Api POST "/api/v1/groups/$Gid/sessions/$($session.id)/close" | Out-Null
  return $registered
}

function Show-Summary($Groups) {
  Write-Host ''
  Write-Host 'Resumen:' -ForegroundColor Cyan
  foreach ($g in $Groups) {
    $d = Invoke-Api GET "/api/v1/groups/$($g.id)/dashboard"
    $pct = if ($null -eq $d.groupPercentage) { 'sin sesiones' } else { "$($d.groupPercentage) %" }
    Write-Host ("  {0} ({1}): {2} alumnos, {3} sesiones cerradas, asistencia {4}" -f `
        $g.name, $g.id, @($d.students).Count, $d.closedSessions, $pct)
  }
  Write-Host ''
  Write-Host 'Ver el dashboard:'
  foreach ($g in $Groups) {
    Write-Host "  curl.exe -H `"X-Debug-User: $Teacher`" $BaseUrl/api/v1/groups/$($g.id)/dashboard"
  }
  Write-Host "  Frontend: http://localhost:5173/groups (perfil local, usuario $Teacher)"
}

Wait-Backend
# En PowerShell 5, un arreglo JSON vacío llega como un solo elemento; se aplana.
$existing = @((Invoke-Api GET '/api/v1/groups') | ForEach-Object { $_ })
$found = @($existing | Where-Object { $n = $_.name; @($SeedGroups | Where-Object { $_.name -eq $n }).Count -gt 0 })
if ($found.Count -gt 0) {
  Write-Host "Ya existen datos de ejemplo para $Teacher; no se escribe nada." -ForegroundColor Yellow
  Write-Host 'Para recargarlos: docker compose down; docker compose up -d --build; ./scripts/seed-local.ps1'
  Show-Summary $found
  exit 0
}

$allStudents = @(Read-Students)
$created = @()
$index = 0
foreach ($sg in $SeedGroups) {
  $index++
  $g = Invoke-Api POST '/api/v1/groups' @{ name = $sg.name; subject = $sg.subject; period = $sg.period }
  $import = Import-Csv-ToGroup $g.id $sg.students
  Write-Host ("Grupo '{0}' creado; CSV: {1} inscritos, {2} rechazados" -f $g.name, $import.enrolled, $import.rejected)
  $students = @($allStudents | Select-Object -First $sg.students)
  if ($History) {
    $items = New-HistoryItems $g.id $g.name $index $students
    $batches = Write-DynamoItems $items
    Write-Host ("  Historial: {0} sesiones escritas en DynamoDB Local ({1} ítems, {2} lotes)" -f $HistoryWeeks, $items.Count, $batches)
  }
  $registered = Invoke-LiveSession $g.id $students
  Write-Host "  Sesión en vivo: $registered registros por la API, 1 corrección a JUSTIFICADO, cerrada"
  $created += $g
}
Show-Summary $created
