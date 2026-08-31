# Loads KEY=value pairs from .env (repo root) into the CURRENT PowerShell session's environment
# variables. Spring Boot does not read .env files itself (see README.md) - this script is the
# "correct local approach" referenced there.
#
# Usage (must be dot-sourced so the variables persist in your shell):
#
#   . .\scripts\load-env.ps1
#
# Then, in the same session:
#
#   cd backend
#   mvn spring-boot:run
#
# This script only ever prints variable NAMES, never their values, so secrets never appear in
# your terminal output or history.

$envFile = Join-Path $PSScriptRoot "..\.env"

if (-not (Test-Path $envFile)) {
    Write-Host "No .env file found at $envFile" -ForegroundColor Yellow
    Write-Host "Copy .env.example to .env and fill in your values first:" -ForegroundColor Yellow
    Write-Host "  Copy-Item .env.example .env" -ForegroundColor Yellow
    return
}

$count = 0
Get-Content $envFile | ForEach-Object {
    $line = $_.Trim()
    if ($line -eq "" -or $line.StartsWith("#")) {
        return
    }
    $idx = $line.IndexOf("=")
    if ($idx -lt 1) {
        return
    }
    $name = $line.Substring(0, $idx).Trim()
    $value = $line.Substring($idx + 1).Trim()
    if ($value.Length -ge 2 -and (
            ($value.StartsWith('"') -and $value.EndsWith('"')) -or
            ($value.StartsWith("'") -and $value.EndsWith("'")))) {
        $value = $value.Substring(1, $value.Length - 2)
    }
    if ($value -eq "") {
        return
    }
    Set-Item -Path "Env:$name" -Value $value
    $script:count++
    Write-Host "  set $name" -ForegroundColor DarkGray
}

Write-Host "Loaded $count environment variable(s) from .env for this session." -ForegroundColor Green
