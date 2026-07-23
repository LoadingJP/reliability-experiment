#Requires -Version 5.1

param(
    [int] $Retries = 60,
    [int] $DelaySeconds = 2
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

. "$PSScriptRoot/runtime-common.ps1"

Set-RepositoryRoot
Assert-DockerAvailable

Write-Step "Starting Kafka infrastructure"
Invoke-LoggedCommand -FilePath "docker" -Arguments @("compose", "up", "-d", "kafka", "kafka-init")

Write-Step "Waiting for Kafka and topic initialization"
& "$PSScriptRoot/wait-for-health.ps1" -InfrastructureOnly -Retries $Retries -DelaySeconds $DelaySeconds
