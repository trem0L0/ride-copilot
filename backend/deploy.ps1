$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

Write-Host "=== 1/6 Vérification de la connexion Cloudflare ===" -ForegroundColor Cyan
$whoami = npx wrangler whoami 2>&1 | Out-String
if ($whoami -match "not authenticated") {
    Write-Host "Ouverture du navigateur pour connecter Wrangler à ton compte Cloudflare..." -ForegroundColor Yellow
    npx wrangler login
}

Write-Host "=== 2/6 Création / récupération D1 (tafer-db) ===" -ForegroundColor Cyan
$d1ListJson = npx wrangler d1 list --json 2>$null | Out-String
$d1List = $d1ListJson | ConvertFrom-Json
$d1 = $d1List | Where-Object { $_.name -eq "tafer-db" } | Select-Object -First 1
if (-not $d1) {
    $d1Out = npx wrangler d1 create tafer-db 2>&1 | Out-String
    Write-Host $d1Out
    if ($d1Out -match 'database_id\s*=\s*"([0-9a-f-]+)"') {
        $d1Id = $Matches[1]
    } else {
        $d1List = (npx wrangler d1 list --json | ConvertFrom-Json)
        $d1Id = ($d1List | Where-Object { $_.name -eq "tafer-db" } | Select-Object -First 1).uuid
    }
} else {
    $d1Id = $d1.uuid
    Write-Host "D1 tafer-db déjà existante: $d1Id"
}

Write-Host "=== 3/6 Création / récupération KV (CONFIG_KV) ===" -ForegroundColor Cyan
$kvListJson = npx wrangler kv namespace list 2>$null | Out-String
$kvList = $kvListJson | ConvertFrom-Json
$kv = $kvList | Where-Object { $_.title -like "*CONFIG_KV*" } | Select-Object -First 1
if (-not $kv) {
    $kvOut = npx wrangler kv namespace create CONFIG_KV 2>&1 | Out-String
    Write-Host $kvOut
    if ($kvOut -match 'id\s*=\s*"([0-9a-f]+)"') {
        $kvId = $Matches[1]
    } else {
        $kvList = (npx wrangler kv namespace list | ConvertFrom-Json)
        $kvId = ($kvList | Where-Object { $_.title -like "*CONFIG_KV*" } | Select-Object -First 1).id
    }
} else {
    $kvId = $kv.id
    Write-Host "KV CONFIG_KV déjà existant: $kvId"
}

Write-Host "=== 4/6 Mise à jour de wrangler.toml ===" -ForegroundColor Cyan
$toml = Get-Content "wrangler.toml" -Raw
$toml = $toml -replace '(?m)^database_id = "[^"]+"', "database_id = `"$d1Id`""
$toml = $toml -replace '(?m)^id = "[^"]+"', "id = `"$kvId`""
Set-Content "wrangler.toml" $toml -NoNewline

Write-Host "=== 5/6 Initialisation du schéma D1 et secret ADMIN_TOKEN ===" -ForegroundColor Cyan
npx wrangler d1 execute tafer-db --remote --file=./schema.sql

$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$bytes = New-Object byte[] 32
$rng.GetBytes($bytes)
$adminToken = [BitConverter]::ToString($bytes).Replace("-", "").ToLower()
$adminToken | npx wrangler secret put ADMIN_TOKEN

Write-Host "=== 6/6 Déploiement du Worker tafer-api ===" -ForegroundColor Cyan
$deployOut = npx wrangler deploy 2>&1 | Out-String
Write-Host $deployOut

if ($deployOut -match '(https://tafer-api\.[a-zA-Z0-9-]+\.workers\.dev)') {
    $apiUrl = $Matches[1]
    Write-Host "`nPush initial de parser_config.json vers $apiUrl/v1/admin/config..." -ForegroundColor Cyan
    Invoke-RestMethod -Method Post `
      -Uri "$apiUrl/v1/admin/config" `
      -Headers @{ Authorization = "Bearer $adminToken" } `
      -ContentType "application/json" `
      -InFile "..\parser_config.json" | Out-Null
    Write-Host "`n=== SUCCÈS ===" -ForegroundColor Green
    Write-Host "API URL     : $apiUrl" -ForegroundColor Green
    Write-Host "ADMIN_TOKEN : $adminToken (note-le dans ton coffre-fort !)" -ForegroundColor Yellow
}
