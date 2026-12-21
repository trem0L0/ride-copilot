<#
.SYNOPSIS
    Broadcast an in-app notification (banner + modal popup + Android notification)
    to all Tafer beta testers via parser_config.json.

.EXAMPLE
    .\scripts\send_beta_notification.ps1 -Title "Nouvelle mise a jour" -Body "Telechargez la v2.4.1 pour de meilleures detections." -Severity "info" -DisplayMode "both" -Push

.EXAMPLE
    .\scripts\send_beta_notification.ps1 -Disable -Push
#>
param(
    [string]$Id = ("beta_msg_" + (Get-Date -Format "yyyyMMdd_HHmm")),
    [string]$Title = "",
    [string]$Body = "",
    [string]$TitleHi = "",
    [string]$BodyHi = "",
    [ValidateSet("info", "success", "warning", "urgent")]
    [string]$Severity = "info",
    [ValidateSet("banner", "dialog", "both")]
    [string]$DisplayMode = "both",
    [string]$CtaLabel = "",
    [string]$CtaUrl = "",
    [switch]$NonDismissible,
    [int]$MaxVersionCode = 0,
    [switch]$Disable,
    [switch]$Push
)

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
$ConfigPath = Join-Path $RepoRoot "parser_config.json"

if (-not (Test-Path $ConfigPath)) {
    throw "parser_config.json not found at $ConfigPath"
}

$json = Get-Content -Raw -Encoding UTF8 $ConfigPath | ConvertFrom-Json

if ($Disable) {
    $json.announcement.enabled = $false
    $json.announcements = @()
    Write-Host "Disabled active announcement in parser_config.json" -ForegroundColor Yellow
} else {
    if ([string]::IsNullOrWhiteSpace($Title) -or [string]::IsNullOrWhiteSpace($Body)) {
        throw "Provide -Title and -Body (or pass -Disable to turn off announcements)."
    }

    $ann = [ordered]@{
        enabled             = $true
        id                  = $Id
        severity            = $Severity
        display_mode        = $DisplayMode
        system_notification = $true
        title               = $Title
        body                = $Body
        cta_label           = $CtaLabel
        cta_url             = $CtaUrl
        dismissible         = (-not $NonDismissible.IsPresent)
    }
    if (-not [string]::IsNullOrWhiteSpace($TitleHi)) { $ann["title_hi"] = $TitleHi }
    if (-not [string]::IsNullOrWhiteSpace($BodyHi))  { $ann["body_hi"]  = $BodyHi }
    if ($MaxVersionCode -gt 0)                       { $ann["max_version_code"] = $MaxVersionCode }

    $json.announcement = $ann
    Write-Host "Configured announcement '$Id' ($Severity / $DisplayMode) -> '$Title'" -ForegroundColor Green
}

$outJson = $json | ConvertTo-Json -Depth 12
[System.IO.File]::WriteAllText($ConfigPath, $outJson + "`n", (New-Object System.Text.UTF8Encoding($false)))

# Validate round-trip JSON
$null = Get-Content -Raw -Encoding UTF8 $ConfigPath | ConvertFrom-Json
Write-Host "parser_config.json updated and validated." -ForegroundColor Cyan

if ($Push) {
    Push-Location $RepoRoot
    try {
        git add parser_config.json
        $commitMsg = if ($Disable) { "chore(config): disable beta announcement" } else { "chore(config): broadcast beta announcement $Id" }
        git commit -m $commitMsg
        git push
        Write-Host "Pushed to GitHub! Beta testers will receive it automatically on next sync (within 1-15 min)." -ForegroundColor Green
    } finally {
        Pop-Location
    }
} else {
    Write-Host "Run with -Push (or git commit & push parser_config.json) to publish live to all beta testers." -ForegroundColor Gray
}
