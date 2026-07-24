#Requires -Version 5.1

param(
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

Write-Step "Verifying infrastructure and service health"
& "$PSScriptRoot/wait-for-health.ps1" -Retries $Retries -DelaySeconds $DelaySeconds -FraudUrl $FraudUrl -PaymentUrl $PaymentUrl -EventConsumerUrl $EventConsumerUrl

Write-Step "Verifying runtime admin controls"
$fraudMode = Invoke-JsonPost -Url "$FraudUrl/admin/mode?mode=NORMAL"
if ($fraudMode.currentMode -ne "NORMAL") {
    throw "Fraud Service did not switch to NORMAL. Response: $($fraudMode | ConvertTo-Json -Depth 8)"
}

$paymentMode = Invoke-JsonPost -Url "$PaymentUrl/admin/resilience-mode?mode=BASELINE"
if ($paymentMode.currentMode -ne "BASELINE") {
    throw "Payment Service did not switch to BASELINE. Response: $($paymentMode | ConvertTo-Json -Depth 8)"
}

$idempotencyMode = Invoke-JsonPost -Url "$PaymentUrl/admin/idempotency-mode?mode=ATOMIC"
if ($idempotencyMode.currentIdempotencyMode -ne "ATOMIC") {
    throw "Payment Service did not switch to ATOMIC idempotency. Response: $($idempotencyMode | ConvertTo-Json -Depth 8)"
}

$consumerMode = Invoke-JsonPost -Url "$EventConsumerUrl/admin/mode?mode=IDEMPOTENT"
if ($consumerMode.currentMode -ne "IDEMPOTENT") {
    throw "Event Consumer did not switch to IDEMPOTENT. Response: $($consumerMode | ConvertTo-Json -Depth 8)"
}

$consumerFaultMode = Invoke-JsonPost -Url "$EventConsumerUrl/admin/fault-mode?mode=NORMAL"
if ($consumerFaultMode.currentFaultMode -ne "NORMAL") {
    throw "Event Consumer did not switch to NORMAL fault mode. Response: $($consumerFaultMode | ConvertTo-Json -Depth 8)"
}

$consumerStatus = Invoke-RestMethod -Uri "$EventConsumerUrl/admin/status" -TimeoutSec 5
if ($null -eq $consumerStatus.currentMode -or $null -eq $consumerStatus.currentFaultMode) {
    throw "Event Consumer status endpoint did not return current mode fields. Response: $($consumerStatus | ConvertTo-Json -Depth 8)"
}

Write-Step "Capturing Event Consumer metrics before payment"
$eventsBefore = Get-ActuatorMetricValue -BaseUrl $EventConsumerUrl -MetricName "event.consumer.events.received.total"
$ledgerBefore = Get-ActuatorMetricValue -BaseUrl $EventConsumerUrl -MetricName "event.consumer.ledger.effects.created.total"

Write-Step "Submitting one successful payment"
$timestamp = (Get-Date).ToUniversalTime().ToString("yyyyMMddHHmmssfff")
$requestId = "runtime-smoke-$timestamp"
$idempotencyKey = "runtime-smoke-key-$timestamp"
$paymentBody = @{
    requestId = $requestId
    runId = "runtime-smoke"
    accountId = "account-runtime"
    merchantId = "merchant-runtime"
    amount = 25.00
    currency = "USD"
}

$payment = Invoke-JsonPost -Url "$PaymentUrl/payments" -Headers @{ "Idempotency-Key" = $idempotencyKey } -Body $paymentBody
if ($payment.paymentStatus -ne "APPROVED") {
    throw "Payment was not approved. Response: $($payment | ConvertTo-Json -Depth 8)"
}
if ([string]::IsNullOrWhiteSpace($payment.paymentId)) {
    throw "Payment response did not include a paymentId. Response: $($payment | ConvertTo-Json -Depth 8)"
}
Write-Host "Payment accepted with paymentId=$($payment.paymentId)."

Write-Step "Waiting for Kafka event consumption and ledger effect"
Wait-MetricIncrease -BaseUrl $EventConsumerUrl -MetricName "event.consumer.events.received.total" -Before $eventsBefore -Retries $Retries -DelaySeconds $DelaySeconds | Out-Null
Wait-MetricIncrease -BaseUrl $EventConsumerUrl -MetricName "event.consumer.ledger.effects.created.total" -Before $ledgerBefore -Retries $Retries -DelaySeconds $DelaySeconds | Out-Null

Write-Host "Runtime smoke verification completed successfully."
