<#
.SYNOPSIS
Pulls DevLens notes, Screen Blueprints, and screenshots from an Android debug/dev app over ADB.
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidatePattern('^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$')]
    [string]$Package,

    [string]$Serial,

    [string]$OutDir = (Join-Path (Get-Location) 'devlens-reports'),

    [switch]$IncludeScreenshots,

    [switch]$Preview
)

$ErrorActionPreference = 'Stop'
$adb = (Get-Command adb -CommandType Application -TotalCount 1).Source
$adbPrefix = if ($Serial) { @('-s', $Serial) } else { @() }

$state = & $adb @adbPrefix get-state
if ($LASTEXITCODE -or $state -ne 'device') {
    throw 'No ADB device is available. Connect a device/emulator or pass -Serial.'
}

$encoded = & $adb @adbPrefix shell run-as $Package base64 files/devlens/notes.json 2>$null
if ($LASTEXITCODE -or -not $encoded) {
    Write-Output "No notes.json found for $Package."
    return
}

$notesJson = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String(($encoded -join '')))
$notes = $notesJson | ConvertFrom-Json

if ($Preview) {
    foreach ($note in $notes) {
        $screen = if ($note.target.screenName) { $note.target.screenName } else { 'Unknown' }
        $component = if ($note.target.componentName) { $note.target.componentName } else { 'Surface' }
        Write-Output "[$($note.action)] $screen -> $component : $($note.comment)"
    }
    return
}

New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$notesPath = Join-Path $OutDir 'notes.json'
[System.IO.File]::WriteAllText($notesPath, $notesJson, [System.Text.UTF8Encoding]::new($false))
Write-Output "Saved $($notes.Count) note(s) to $notesPath"

$reportsList = & $adb @adbPrefix shell run-as $Package ls files/devlens/reports 2>$null
if ($LASTEXITCODE -eq 0 -and $reportsList) {
    $reportsDir = Join-Path $OutDir 'reports'
    New-Item -ItemType Directory -Force -Path $reportsDir | Out-Null
    foreach ($entry in ($reportsList -split '\r?\n' | Where-Object { $_ -match '\.(md|json)$' })) {
        $b64 = & $adb @adbPrefix shell run-as $Package base64 "files/devlens/reports/$entry"
        if ($LASTEXITCODE -eq 0 -and $b64) {
            $bytes = [Convert]::FromBase64String(($b64 -join ''))
            [System.IO.File]::WriteAllBytes((Join-Path $reportsDir $entry), $bytes)
        }
    }
    Write-Output "Synced reports to $reportsDir"
}

if ($IncludeScreenshots) {
    $shotsList = & $adb @adbPrefix shell run-as $Package ls files/devlens/screenshots 2>$null
    if ($LASTEXITCODE -eq 0 -and $shotsList) {
        $shotsDir = Join-Path $OutDir 'screenshots'
        New-Item -ItemType Directory -Force -Path $shotsDir | Out-Null
        foreach ($shot in ($shotsList -split '\r?\n' | Where-Object { $_ -match '\.png$' })) {
            $b64 = & $adb @adbPrefix shell run-as $Package base64 "files/devlens/screenshots/$shot"
            if ($LASTEXITCODE -eq 0 -and $b64) {
                $bytes = [Convert]::FromBase64String(($b64 -join ''))
                [System.IO.File]::WriteAllBytes((Join-Path $shotsDir $shot), $bytes)
            }
        }
        Write-Output "Synced screenshots to $shotsDir"
    }
}
