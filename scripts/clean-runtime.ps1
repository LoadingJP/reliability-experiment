#Requires -Version 5.1

param(
    [switch] $RemoveVolumes,
    [switch] $RemoveLocalData
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

. "$PSScriptRoot/runtime-common.ps1"

Set-RepositoryRoot
Assert-DockerAvailable

$downArguments = @("compose", "down", "--remove-orphans")
if ($RemoveVolumes) {
    $downArguments += "--volumes"
    Write-Host "Named Docker volumes will be removed because -RemoveVolumes was supplied."
} else {
    Write-Host "Named Docker volumes will be preserved. Add -RemoveVolumes to delete Kafka and service database volumes."
}

Write-Step "Cleaning Docker runtime resources"
Invoke-LoggedCommand -FilePath "docker" -Arguments $downArguments

if ($RemoveLocalData) {
    Write-Step "Removing local data directory"
    $root = Get-RepositoryRoot
    $dataPath = Assert-PathInsideRepository -Path (Join-Path $root "data")
    if (Test-Path -LiteralPath $dataPath) {
        Write-Host "Removing $dataPath"
        Remove-Item -LiteralPath $dataPath -Recurse -Force
    } else {
        Write-Host "No local data directory exists at $dataPath."
    }
} else {
    Write-Host "Local ./data directory was preserved. Add -RemoveLocalData to delete it."
}
