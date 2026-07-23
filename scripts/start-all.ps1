#Requires -Version 5.1

param(
    [switch] $NoBuild,
    [int] $Retries = 90,
    [int] $DelaySeconds = 2
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

. "$PSScriptRoot/runtime-common.ps1"

Set-RepositoryRoot
Assert-DockerAvailable

try {
    if (-not $NoBuild) {
        Write-Step "Building service images"
        Invoke-LoggedCommand -FilePath "docker" -Arguments @("compose", "build")
    }

    Write-Step "Starting the full runtime"
    Invoke-LoggedCommand -FilePath "docker" -Arguments @("compose", "up", "-d")

    Write-Step "Waiting for runtime health"
    & "$PSScriptRoot/wait-for-health.ps1" -Retries $Retries -DelaySeconds $DelaySeconds
} catch {
    Write-Host ""
    Write-Host "Startup failed. Showing recent Compose logs for diagnosis."
    try {
        & "$PSScriptRoot/show-logs.ps1" -Tail 200
    } catch {
        Write-Host "Could not show logs: $($_.Exception.Message)"
    }
    throw
}
