#Requires -Version 5.1

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

. "$PSScriptRoot/runtime-common.ps1"

Set-RepositoryRoot
Assert-DockerAvailable

Write-Step "Stopping the runtime without deleting volumes"
Invoke-LoggedCommand -FilePath "docker" -Arguments @("compose", "down", "--remove-orphans")

Write-Host "Runtime stopped. Named volumes are preserved."
