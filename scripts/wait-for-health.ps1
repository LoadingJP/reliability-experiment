#Requires -Version 5.1

param(
    [switch] $InfrastructureOnly,
    [int] $Retries = 60,
    [int] $DelaySeconds = 2,
    [string] $FraudUrl = "http://localhost:8081",
    [string] $PaymentUrl = "http://localhost:8080",
    [string] $EventConsumerUrl = "http://localhost:8082"
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

. "$PSScriptRoot/runtime-common.ps1"

Set-RepositoryRoot
Assert-DockerAvailable

Write-Step "Checking Kafka container health"
Wait-KafkaReady -Retries $Retries -DelaySeconds $DelaySeconds | Out-Null
Assert-KafkaTopicExists -Topic "payment-events"

if ($InfrastructureOnly) {
    Write-Host "Infrastructure-only health checks completed."
    exit 0
}

Write-Step "Checking HTTP service health"
Wait-HttpHealth -Name "Fraud Service" -Url "$FraudUrl/actuator/health" -Retries $Retries -DelaySeconds $DelaySeconds | Out-Null
Wait-HttpHealth -Name "Payment Service" -Url "$PaymentUrl/actuator/health" -Retries $Retries -DelaySeconds $DelaySeconds | Out-Null
Wait-HttpHealth -Name "Event Consumer" -Url "$EventConsumerUrl/actuator/health" -Retries $Retries -DelaySeconds $DelaySeconds | Out-Null

Write-Host "Runtime health checks completed."
