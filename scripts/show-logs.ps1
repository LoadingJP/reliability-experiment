#Requires -Version 5.1

param(
    [string[]] $Service = @(),
    [int] $Tail = 200,
    [switch] $Follow
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

. "$PSScriptRoot/runtime-common.ps1"

Set-RepositoryRoot
Assert-DockerAvailable

$arguments = @("compose", "logs", "--tail", $Tail.ToString())
if ($Follow) {
    $arguments += "-f"
}
$arguments += $Service

Write-Step "Showing Compose logs"
Invoke-LoggedCommand -FilePath "docker" -Arguments $arguments
