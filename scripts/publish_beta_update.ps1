<#
.SYNOPSIS
    Trigger a native in-app APK update for all Tafer beta testers via parser_config.json
    and (optionally) create a GitHub Release tag so GitHub Actions publishes Tafer-Beta.apk.

.EXAMPLE
    .\scripts\publish_beta_update.ps1 -VersionCode 39 -VersionName "2.4.1" -Notes "Better Rapido parser & bug fixes" -NotesFr "Meilleure detection Rapido et correctifs" -Tag -Push
#>
param(
    [Parameter(Mandatory = $true)]
    [int]$VersionCode,

    [Parameter(Mandatory = $true)]
    [string]$VersionName,

    [string]$ApkUrl = "https://github.com/trem0L0/ride-copilot/releases/latest/download/Tafer.apk",
    [string]$Notes = "Bug fixes and improvements.",
    [Parameter(Mandatory = $true)]
    [ValidatePattern("^[0-9a-fA-F]{64}$")]
    [string]$Sha256,
    [switch]$ForceUpdate,
    [switch]$SyncCloudflare,
    [switch]$Tag,
    [switch]$Push
)

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
$ConfigPath = Join-Path $RepoRoot "parser_config.json"

$json = Get-Content -Raw -Encoding UTF8 $ConfigPath | ConvertFrom-Json

$json.app_update = [ordered]@{
    enabled             = $true
    latest_version_code = $VersionCode
    latest_version_name = $VersionName
    apk_url             = $ApkUrl
    release_notes       = $Notes
    force_update        = $ForceUpdate.IsPresent
    sha256              = $Sha256.Trim().ToLower()
}

$outJson = $json | ConvertTo-Json -Depth 12
[System.IO.File]::WriteAllText($ConfigPath, $outJson + "`n", (New-Object System.Text.UTF8Encoding($false)))
$null = Get-Content -Raw -Encoding UTF8 $ConfigPath | ConvertFrom-Json

Write-Host "Updated parser_config.json -> app_update v$VersionName (code $VersionCode)" -ForegroundColor Green

if ($SyncCloudflare) {
    Push-Location (Join-Path $RepoRoot "backend")
    try {
        npx wrangler kv key put --binding=CONFIG_KV --remote parser_config_json --path=../parser_config.json
    } finally {
        Pop-Location
    }
}

if ($Push) {
    Push-Location $RepoRoot
    try {
        git add parser_config.json
        git commit -m "chore(release): publish in-app update v$VersionName ($VersionCode)"
        git push
        if ($Tag) {
            $tagName = "v$VersionName"
            git tag -f $tagName
            git push -f origin $tagName
            Write-Host "Pushed tag $tagName -> GitHub Actions will build and attach Tafer.apk to GitHub Releases." -ForegroundColor Cyan
        }
    } finally {
        Pop-Location
    }
} else {
    Write-Host "Pass -Tag -Push to publish the GitHub Release and trigger the in-app update for all beta testers." -ForegroundColor Gray
}
