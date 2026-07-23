#Requires -Version 5.1

param(
    [switch] $BuildDockerImages
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

. "$PSScriptRoot/runtime-common.ps1"

Set-RepositoryRoot

Write-Step "Checking Java and Maven"
Test-RequiredCommand "java"
Test-RequiredCommand "mvn"
Invoke-LoggedCommand -FilePath "java" -Arguments @("-version")
Invoke-LoggedCommand -FilePath "mvn" -Arguments @("--version")

Write-Step "Building and testing the Maven reactor"
Invoke-LoggedCommand -FilePath "mvn" -Arguments @("clean", "verify")

if ($BuildDockerImages) {
    Write-Step "Building Docker images"
    Assert-DockerAvailable
    Invoke-LoggedCommand -FilePath "docker" -Arguments @("compose", "build")
} else {
    Write-Host "Docker image build was not requested. Use -BuildDockerImages to build Compose images."
}
