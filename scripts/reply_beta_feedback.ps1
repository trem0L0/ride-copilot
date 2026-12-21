<#
.SYNOPSIS
    Post a reply into the in-app Tafer Beta Support/Discussion channel via parser_config.json.
    Leave -TargetAlias, -TargetPhone, and -TargetInstallId empty to post to ALL beta testers,
    or specify one of them to reply directly to a specific tester (they also get an Android notification).

.EXAMPLE
    .\scripts\reply_beta_feedback.ps1 -TargetAlias "rahul" -Message "Thanks Rahul! Fixed in v2.4.1." -MessageFr "Merci Rahul ! Corrige en v2.4.1." -Push
#>
param(
    [string]$Id = ("reply_" + (Get-Date -Format "yyyyMMdd_HHmmss")),
    [string]$Author = "Tafer Team",
    [string]$Message = "",
    [string]$TargetAlias = "",
    [string]$TargetPhone = "",
    [string]$TargetInstallId = "",
    [string]$SupportEmail = "",
    [switch]$Push
)

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
$ConfigPath = Join-Path $RepoRoot "parser_config.json"

$json = Get-Content -Raw -Encoding UTF8 $ConfigPath | ConvertFrom-Json
if ($null -eq $json.feedback_channel) {
    throw "feedback_channel section not found in parser_config.json"
}

if (-not [string]::IsNullOrWhiteSpace($SupportEmail)) {
    $json.feedback_channel.support_email = $SupportEmail.Trim()
}

if (-not [string]::IsNullOrWhiteSpace($Message)) {
    $reply = [ordered]@{
        id                = $Id
        author            = $Author
        message           = $Message
        timestamp_iso     = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ")
        target_install_id = $TargetInstallId.Trim()
        target_alias      = $TargetAlias.Trim()
        target_phone      = $TargetPhone.Trim()
    }
    $existing = @($json.feedback_channel.replies)
    $existing += $reply
    $json.feedback_channel.replies = $existing
    Write-Host "Added reply '$Id' (target: $(if ($TargetAlias -or $TargetPhone -or $TargetInstallId) { "$TargetAlias $TargetPhone $TargetInstallId".Trim() } else { 'ALL testers' }))" -ForegroundColor Green
}

$outJson = $json | ConvertTo-Json -Depth 12
[System.IO.File]::WriteAllText($ConfigPath, $outJson + "`n", (New-Object System.Text.UTF8Encoding($false)))
$null = Get-Content -Raw -Encoding UTF8 $ConfigPath | ConvertFrom-Json
Write-Host "parser_config.json updated and validated." -ForegroundColor Cyan

if ($Push) {
    Push-Location $RepoRoot
    try {
        git add parser_config.json
        git commit -m "chore(support): post beta feedback reply $Id"
        git push
        Write-Host "Pushed! The tester will receive a notification and see your reply in the Support tab." -ForegroundColor Green
    } finally {
        Pop-Location
    }
} else {
    Write-Host "Run with -Push to publish the reply live." -ForegroundColor Gray
}
