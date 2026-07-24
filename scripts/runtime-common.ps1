#Requires -Version 5.1

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"

function Get-RepositoryRoot {
    return (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot "..")).Path
}

function Set-RepositoryRoot {
    $root = Get-RepositoryRoot
    Set-Location -LiteralPath $root
    Write-Host "Repository root: $root"
}

function Format-CommandLine {
    param(
        [Parameter(Mandatory = $true)]
        [string] $FilePath,

        [string[]] $Arguments = @()
    )

    $tokens = @($FilePath) + $Arguments
    return ($tokens | ForEach-Object {
        if ($_ -match "\s") {
            '"' + $_ + '"'
        } else {
            $_
        }
    }) -join " "
}

function Write-Step {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Message
    )

    Write-Host ""
    Write-Host "==> $Message"
}

function Test-RequiredCommand {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Name
    )

    if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
        throw "Required tool '$Name' was not found on PATH. Install it or open a shell where it is available, then retry."
    }
}

function Invoke-LoggedCommand {
    param(
        [Parameter(Mandatory = $true)]
        [string] $FilePath,

        [string[]] $Arguments = @()
    )

    Write-Host (">>> " + (Format-CommandLine -FilePath $FilePath -Arguments $Arguments))
    & $FilePath @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "Command failed with exit code ${LASTEXITCODE}: $(Format-CommandLine -FilePath $FilePath -Arguments $Arguments)"
    }
}

function Invoke-ExternalCapture {
    param(
        [Parameter(Mandatory = $true)]
        [string] $FilePath,

        [string[]] $Arguments = @()
    )

    Write-Host (">>> " + (Format-CommandLine -FilePath $FilePath -Arguments $Arguments))
    $output = & $FilePath @Arguments 2>&1
    if ($LASTEXITCODE -ne 0) {
        $rendered = ($output | Out-String).Trim()
        throw "Command failed with exit code ${LASTEXITCODE}: $(Format-CommandLine -FilePath $FilePath -Arguments $Arguments)`n$rendered"
    }
    return $output
}

function Assert-DockerAvailable {
    Test-RequiredCommand "docker"
    Invoke-LoggedCommand -FilePath "docker" -Arguments @("--version")
    Invoke-LoggedCommand -FilePath "docker" -Arguments @("compose", "version")
}

function Get-KafkaTopics {
    return Invoke-ExternalCapture -FilePath "docker" -Arguments @(
        "compose", "exec", "-T", "kafka",
        "kafka-topics", "--bootstrap-server", "localhost:9092", "--list"
    )
}

function Wait-KafkaReady {
    param(
        [int] $Retries = 60,
        [int] $DelaySeconds = 2
    )

    $lastError = $null
    for ($attempt = 1; $attempt -le $Retries; $attempt++) {
        try {
            $topics = Get-KafkaTopics
            Write-Host "Kafka is reachable."
            return $topics
        } catch {
            $lastError = $_.Exception.Message
            Write-Host "Kafka is not ready yet ($attempt/$Retries)."
            Start-Sleep -Seconds $DelaySeconds
        }
    }

    throw "Kafka did not become reachable after $Retries attempts. Last error: $lastError"
}

function Assert-KafkaTopicExists {
    param(
        [string] $Topic = "payment-events"
    )

    $topics = Get-KafkaTopics
    if ($topics -notcontains $Topic) {
        $rendered = ($topics | Out-String).Trim()
        throw "Kafka topic '$Topic' was not found. Topics:`n$rendered"
    }
    Write-Host "Kafka topic '$Topic' exists."
}

function Wait-HttpHealth {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Name,

        [Parameter(Mandatory = $true)]
        [string] $Url,

        [int] $Retries = 60,
        [int] $DelaySeconds = 2
    )

    $lastError = $null
    for ($attempt = 1; $attempt -le $Retries; $attempt++) {
        try {
            Write-Host ">>> Invoke-RestMethod $Url"
            $health = Invoke-RestMethod -Uri $Url -TimeoutSec 5
            if ($health.status -eq "UP") {
                Write-Host "$Name health is UP."
                return $health
            }
            $lastError = "status=$($health.status)"
        } catch {
            $lastError = $_.Exception.Message
        }

        Write-Host "$Name health is not ready yet ($attempt/$Retries)."
        Start-Sleep -Seconds $DelaySeconds
    }

    throw "$Name did not report UP at $Url after $Retries attempts. Last error: $lastError"
}

function Invoke-JsonPost {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Url,

        [object] $Body = $null,

        [hashtable] $Headers = @{}
    )

    Write-Host ">>> Invoke-RestMethod -Method Post $Url"
    if ($null -eq $Body) {
        return Invoke-RestMethod -Method Post -Uri $Url -Headers $Headers -TimeoutSec 10
    }

    $json = $Body | ConvertTo-Json -Depth 8
    return Invoke-RestMethod -Method Post -Uri $Url -ContentType "application/json" -Headers $Headers -Body $json -TimeoutSec 20
}

function Get-ActuatorMetricValue {
    param(
        [Parameter(Mandatory = $true)]
        [string] $BaseUrl,

        [Parameter(Mandatory = $true)]
        [string] $MetricName
    )

    $url = "$BaseUrl/actuator/metrics/$MetricName"
    Write-Host ">>> Invoke-RestMethod $url"
    try {
        $metric = Invoke-RestMethod -Uri $url -TimeoutSec 5
    } catch {
        $response = $_.Exception.Response
        if ($null -ne $response -and [int] $response.StatusCode -eq 404) {
            return 0.0
        }
        throw
    }

    $total = 0.0
    foreach ($measurement in $metric.measurements) {
        $total += [double] $measurement.value
    }
    return $total
}

function Wait-MetricIncrease {
    param(
        [Parameter(Mandatory = $true)]
        [string] $BaseUrl,

        [Parameter(Mandatory = $true)]
        [string] $MetricName,

        [Parameter(Mandatory = $true)]
        [double] $Before,

        [double] $MinimumIncrease = 1.0,

        [int] $Retries = 60,
        [int] $DelaySeconds = 2
    )

    for ($attempt = 1; $attempt -le $Retries; $attempt++) {
        $current = Get-ActuatorMetricValue -BaseUrl $BaseUrl -MetricName $MetricName
        if ($current -ge ($Before + $MinimumIncrease)) {
            Write-Host "$MetricName increased from $Before to $current."
            return $current
        }

        Write-Host "$MetricName has not increased yet ($attempt/$Retries). Current value: $current"
        Start-Sleep -Seconds $DelaySeconds
    }

    throw "$MetricName did not increase by at least $MinimumIncrease from $Before after $Retries attempts."
}

function Assert-PathInsideRepository {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Path
    )

    $root = Get-RepositoryRoot
    $rootWithSeparator = $root.TrimEnd("\") + "\"
    $fullPath = [System.IO.Path]::GetFullPath($Path)

    if ($fullPath -ne $root -and -not $fullPath.StartsWith($rootWithSeparator, [System.StringComparison]::OrdinalIgnoreCase)) {
        throw "Refusing to operate on '$fullPath' because it is outside the repository root '$root'."
    }

    return $fullPath
}
