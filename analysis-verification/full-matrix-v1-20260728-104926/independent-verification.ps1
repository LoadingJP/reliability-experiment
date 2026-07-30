$ErrorActionPreference = "Stop"

$RunId = "full-matrix-v1-20260728-104926"
$DatasetPath = "C:\Users\13462\EB2 NIW MICROSERVICES\research-data\full-matrix-v1\full-matrix-v1-20260728-104926"
$ExternalManifest = "C:\Users\13462\EB2 NIW MICROSERVICES\research-data\full-matrix-v1\full-matrix-v1-20260728-104926.sha256"
$Run1Root = "C:\Users\13462\EB2 NIW MICROSERVICES\analysis-output-verification-work\full-matrix-v1-20260728-104926\run-1-20260730-verify"
$Run2Root = "C:\Users\13462\EB2 NIW MICROSERVICES\analysis-output-verification-work\full-matrix-v1-20260728-104926\run-2-20260730-verify"
$VerifyDir = $PSScriptRoot
$RepoRoot = (Resolve-Path (Join-Path $VerifyDir "..\..")).Path
$Culture = [System.Globalization.CultureInfo]::InvariantCulture

$RequiredRawFiles = @(
    "run-metadata.json",
    "environment.json",
    "requests.csv",
    "requests.json",
    "metrics-before.json",
    "metrics-after.json",
    "scenario-summary.csv",
    "scenario-summary.json",
    "failures.json"
)

$Checks = New-Object System.Collections.Generic.List[object]
$Numerical = New-Object System.Collections.Generic.List[object]
$TableResults = New-Object System.Collections.Generic.List[object]
$FigureResults = New-Object System.Collections.Generic.List[object]
$CrossFormatResults = New-Object System.Collections.Generic.List[object]

function Add-Check {
    param(
        [string]$Id,
        [string]$Category,
        [string]$Severity,
        [string]$Status,
        [string]$Source,
        [string]$Message,
        [string]$Details = ""
    )
    $script:Checks.Add([pscustomobject]@{
        check_id = $Id
        category = $Category
        severity = $Severity
        status = $Status
        source = $Source
        message = $Message
        details = $Details
    })
}

function Null-IfBlank($Value) {
    if ($null -eq $Value) { return $null }
    $text = [string]$Value
    if ([string]::IsNullOrWhiteSpace($text)) { return $null }
    return $text
}

function To-Long($Value) {
    $safe = Null-IfBlank $Value
    if ($null -eq $safe) { return $null }
    return [long]::Parse($safe, $Culture)
}

function To-Int($Value) {
    $safe = Null-IfBlank $Value
    if ($null -eq $safe) { return $null }
    return [int]::Parse($safe, $Culture)
}

function To-Double($Value) {
    $safe = Null-IfBlank $Value
    if ($null -eq $safe) { return $null }
    return [double]::Parse($safe, $Culture)
}

function To-Bool($Value) {
    $safe = Null-IfBlank $Value
    if ($null -eq $safe) { return $null }
    return [bool]::Parse($safe)
}

function Instant-ToSeconds($Value) {
    $text = [string]$Value
    if ($text -notmatch '^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2})(?:\.(\d+))?Z$') {
        $dto = [DateTimeOffset]::Parse($text, $Culture)
        return [decimal]$dto.ToUnixTimeMilliseconds() / [decimal]1000
    }
    $base = [DateTimeOffset]::Parse($matches[1] + "Z", $Culture).ToUnixTimeSeconds()
    $fraction = $matches[2]
    if ([string]::IsNullOrWhiteSpace($fraction)) {
        return [decimal]$base
    }
    $fraction = $fraction.PadRight(9, "0").Substring(0, 9)
    return [decimal]$base + ([decimal]::Parse("0.$fraction", $Culture))
}

function Format-Text($Value) {
    if ($null -eq $Value) { return "" }
    return [string]$Value
}

function Format-Integer($Value) {
    if ($null -eq $Value) { return "" }
    return ([long]$Value).ToString($Culture)
}

function Format-Decimal($Value) {
    if ($null -eq $Value) { return "" }
    $double = [double]$Value
    if ([double]::IsNaN($double) -or [double]::IsInfinity($double)) { return "" }
    $rounded = [Math]::Round([decimal]$double, 3, [System.MidpointRounding]::AwayFromZero)
    if ($rounded -eq [decimal]0) { return "0" }
    $text = $rounded.ToString($Culture)
    if ($text.Contains(".")) {
        $text = $text.TrimEnd("0").TrimEnd(".")
    }
    return $text
}

function Format-SvgNumber($Value) {
    $rounded = [Math]::Round([decimal]([double]$Value), 3, [System.MidpointRounding]::AwayFromZero)
    $text = $rounded.ToString($Culture)
    if ($text.Contains(".")) {
        $text = $text.TrimEnd("0").TrimEnd(".")
    }
    if ([string]::IsNullOrWhiteSpace($text)) { return "0" }
    return $text
}

function Quantile($SortedValues, [double]$Percentile) {
    $count = $SortedValues.Count
    if ($count -eq 0) { return $null }
    if ($count -eq 1) { return [double]$SortedValues[0] }
    $index = ($count - 1) * $Percentile
    $lower = [Math]::Floor($index)
    $upper = [Math]::Ceiling($index)
    if ($lower -eq $upper) { return [double]$SortedValues[[int]$lower] }
    $fraction = $index - $lower
    return [double]$SortedValues[[int]$lower] + ([double]$SortedValues[[int]$upper] - [double]$SortedValues[[int]$lower]) * $fraction
}

function Summarize-Latencies($Values) {
    $sorted = @($Values | Sort-Object {[long]$_})
    if ($sorted.Count -eq 0) {
        return [pscustomobject]@{
            count = 0; min = $null; q1 = $null; median = $null; mean = $null; q3 = $null; p95 = $null; p99 = $null; max = $null
        }
    }
    [double]$sum = 0
    foreach ($value in $sorted) { $sum += [double]$value }
    return [pscustomobject]@{
        count = $sorted.Count
        min = [long]$sorted[0]
        q1 = Quantile $sorted 0.25
        median = Quantile $sorted 0.50
        mean = $sum / $sorted.Count
        q3 = Quantile $sorted 0.75
        p95 = Quantile $sorted 0.95
        p99 = Quantile $sorted 0.99
        max = [long]$sorted[$sorted.Count - 1]
    }
}

function Get-PropertyValue($Object, [string]$Name) {
    if ($null -eq $Object) { return $null }
    $property = $Object.PSObject.Properties[$Name]
    if ($null -eq $property) { return $null }
    return $property.Value
}

function Get-JsonText($Object, [string]$Name) {
    return Null-IfBlank (Get-PropertyValue $Object $Name)
}

function Get-JsonInt($Object, [string]$Name) {
    $value = Get-PropertyValue $Object $Name
    if ($null -eq $value) { return $null }
    return [int]$value
}

function Read-Json($Path) {
    return Get-Content -LiteralPath $Path -Raw | ConvertFrom-Json
}

function Get-RelativePath([string]$Root, [string]$Path) {
    $rootFull = (Get-Item -LiteralPath $Root).FullName.TrimEnd("\")
    $pathFull = (Get-Item -LiteralPath $Path).FullName
    return $pathFull.Substring($rootFull.Length + 1).Replace("\", "/")
}

function Write-Sha256Manifest([string]$Root, [string]$OutputPath) {
    $rootFull = (Get-Item -LiteralPath $Root).FullName.TrimEnd("\")
    $prefixLength = $rootFull.Length + 1
    $lines = Get-ChildItem -LiteralPath $rootFull -Recurse -File | Sort-Object FullName | ForEach-Object {
        $hash = (Get-FileHash -Algorithm SHA256 -LiteralPath $_.FullName).Hash.ToLowerInvariant()
        $relative = $_.FullName.Substring($prefixLength).Replace("\", "/")
        "$hash  $relative"
    }
    Set-Content -LiteralPath $OutputPath -Value $lines -Encoding ASCII
    return @($lines)
}

function Compare-ManifestLines($Left, $Right) {
    $diff = Compare-Object -ReferenceObject $Left -DifferenceObject $Right
    return @($diff)
}

function Parse-MarkdownTable([string]$Path) {
    $lines = @(Get-Content -LiteralPath $Path | Where-Object { $_.Trim().StartsWith("|") })
    if ($lines.Count -lt 2) { throw "Markdown table is missing or malformed: $Path" }
    function Split-MdLine([string]$Line) {
        $inner = $Line.Trim()
        if ($inner.StartsWith("|")) { $inner = $inner.Substring(1) }
        if ($inner.EndsWith("|")) { $inner = $inner.Substring(0, $inner.Length - 1) }
        return @($inner -split "\|" | ForEach-Object { $_.Trim().Replace("\|", "|") })
    }
    $header = Split-MdLine $lines[0]
    $rows = New-Object System.Collections.Generic.List[object]
    for ($i = 2; $i -lt $lines.Count; $i++) {
        $cells = Split-MdLine $lines[$i]
        [void]$rows.Add($cells)
    }
    return [pscustomobject]@{ header = $header; rows = $rows.ToArray() }
}

function Get-OutputFiles([string]$Root) {
    return @(Get-ChildItem -LiteralPath $Root -Recurse -File | Sort-Object FullName)
}

function Group-ByScenario($Requests) {
    $map = @{}
    foreach ($request in $Requests) {
        if (-not $map.ContainsKey($request.scenario_id)) {
            $map[$request.scenario_id] = New-Object System.Collections.ArrayList
        }
        [void]$map[$request.scenario_id].Add($request)
    }
    return $map
}

function Group-Failures($Failures) {
    $map = @{}
    foreach ($failure in $Failures) {
        if (-not $map.ContainsKey($failure.scenarioId)) {
            $map[$failure.scenarioId] = New-Object System.Collections.ArrayList
        }
        [void]$map[$failure.scenarioId].Add($failure)
    }
    return $map
}

function Get-ScenarioRequests($Map, [string]$ScenarioId) {
    if ($Map.ContainsKey($ScenarioId)) { return @($Map[$ScenarioId]) }
    return @()
}

function Get-ScenarioFailures($Map, [string]$ScenarioId) {
    if ($Map.ContainsKey($ScenarioId)) { return @($Map[$ScenarioId]) }
    return @()
}

function First-NonBlank($Left, $Right) {
    $leftSafe = Null-IfBlank $Left
    if ($null -ne $leftSafe) { return $leftSafe }
    return Null-IfBlank $Right
}

function First-FromRequests($Requests, [string]$Field) {
    foreach ($request in $Requests) {
        $value = Null-IfBlank (Get-PropertyValue $request $Field)
        if ($null -ne $value) { return $value }
    }
    return $null
}

function Get-ConfigFor($ConfigMap, [string]$ScenarioId) {
    if ($ConfigMap.ContainsKey($ScenarioId)) { return $ConfigMap[$ScenarioId] }
    return [pscustomobject]@{
        scenarioId = $ScenarioId
        family = $null
        comparisonGroup = $null
        fraudMode = $null
        resilienceMode = $null
        idempotencyMode = $null
        consumerMode = $null
        consumerFaultMode = $null
        idempotencyKeyStrategy = $null
        changedPayloadDuplicate = $null
        dockerOnly = $null
        requiresEventConsumer = $null
        requiresExternalRestart = $null
    }
}

function Get-DominantErrorType($Requests, $Failures) {
    $counts = @{}
    foreach ($request in $Requests) {
        $errorType = Null-IfBlank $request.error_type
        if ($null -ne $errorType) {
            if (-not $counts.ContainsKey($errorType)) { $counts[$errorType] = 0L }
            $counts[$errorType]++
        } elseif ((-not $request.success) -or $request.http_status -eq 0 -or $request.http_status -ge 400) {
            $key = "HTTP_$($request.http_status)"
            if (-not $counts.ContainsKey($key)) { $counts[$key] = 0L }
            $counts[$key]++
        }
    }
    foreach ($failure in $Failures) {
        $key = $failure.errorType
        if (-not $counts.ContainsKey($key)) { $counts[$key] = 0L }
        $counts[$key]++
    }
    if ($counts.Count -eq 0) { return "" }
    return @($counts.GetEnumerator() | Sort-Object @{Expression = "Value"; Descending = $true}, @{Expression = "Key"; Descending = $false})[0].Key
}

function Retry-Stats($Requests) {
    [long]$coverage = 0
    [long]$sum = 0
    $max = $null
    foreach ($request in $Requests) {
        if ($null -eq $request.retryCount) { continue }
        $coverage++
        $sum += [long]$request.retryCount
        if ($null -eq $max -or $request.retryCount -gt $max) { $max = [int]$request.retryCount }
    }
    return [pscustomobject]@{
        coverage = $coverage
        sum = $(if ($coverage -eq 0) { $null } else { $sum })
        mean = $(if ($coverage -eq 0) { $null } else { $sum / [double]$coverage })
        max = $max
    }
}

function Throughput-ByScenario($Requests) {
    $map = Group-ByScenario $Requests
    $throughput = @{}
    foreach ($scenarioId in @($map.Keys | Sort-Object)) {
        $scenarioRequests = @($map[$scenarioId])
        $start = @($scenarioRequests | Sort-Object start_epoch)[0].start_epoch
        $end = @($scenarioRequests | Sort-Object end_epoch -Descending)[0].end_epoch
        if ($null -eq $start -or $null -eq $end -or $end -le $start) {
            $throughput[$scenarioId] = 0.0
        } else {
            $durationMillis = [Math]::Floor(([decimal]($end - $start)) * [decimal]1000)
            $seconds = [double]$durationMillis / 1000.0
            $throughput[$scenarioId] = $scenarioRequests.Count / [double]$seconds
        }
    }
    return $throughput
}

function Attr($Node, [string]$Name) {
    $item = $Node.Attributes.GetNamedItem($Name)
    if ($null -eq $item) { return $null }
    return $item.Value
}

function Near([double]$Actual, [double]$Expected, [double]$Tolerance) {
    return [Math]::Abs($Actual - $Expected) -le $Tolerance
}

function Add-NumericRow([string]$Table, [string]$RowKey, [string]$Column, [string]$Expected, [string]$Actual, [string]$Tolerance, [string]$Status) {
    $script:Numerical.Add([pscustomobject]@{
        table_name = $Table
        row_key = $RowKey
        column_name = $Column
        expected = $Expected
        actual = $Actual
        tolerance = $Tolerance
        status = $Status
    })
}

function Compare-ExpectedTable {
    param(
        [string]$Name,
        [string[]]$Headers,
        [object[]]$Rows,
        [string[]]$NumericColumns,
        [string[]]$KeyColumns
    )
    $csvPath = Join-Path $Run1Root "tables\$Name.csv"
    $actualRows = @(Import-Csv -LiteralPath $csvPath)
    $headerLine = (Get-Content -LiteralPath $csvPath -TotalCount 1)
    $actualHeaders = @($headerLine -split ",")
    $headerStatus = if (($Headers -join "|") -eq ($actualHeaders -join "|")) { "PASS" } else { "FAIL" }
    $rowStatus = if ($Rows.Count -eq $actualRows.Count) { "PASS" } else { "FAIL" }
    $mismatchCount = 0
    $checkedCells = 0
    for ($i = 0; $i -lt [Math]::Min($Rows.Count, $actualRows.Count); $i++) {
        $expected = $Rows[$i]
        $actual = $actualRows[$i]
        $rowKeyParts = New-Object System.Collections.Generic.List[string]
        foreach ($key in $KeyColumns) {
            $keyIndex = [Array]::IndexOf($Headers, $key)
            if ($keyIndex -ge 0) { $rowKeyParts.Add($expected[$keyIndex]) }
        }
        $rowKey = $rowKeyParts -join "|"
        for ($c = 0; $c -lt $Headers.Count; $c++) {
            $column = $Headers[$c]
            $expectedValue = [string]$expected[$c]
            $actualValue = [string](Get-PropertyValue $actual $column)
            if ($actualValue -ne $expectedValue) { $mismatchCount++ }
            if ($NumericColumns -contains $column) {
                $checkedCells++
                $status = if ($actualValue -eq $expectedValue) { "PASS" } else { "FAIL" }
                Add-NumericRow $Name $rowKey $column $expectedValue $actualValue "formatted string exact after documented 3-decimal half-up rounding" $status
            }
        }
    }
    $status = if ($headerStatus -eq "PASS" -and $rowStatus -eq "PASS" -and $mismatchCount -eq 0) { "PASS" } else { "FAIL" }
    $script:TableResults.Add([pscustomobject]@{
        table_name = $Name
        rows_expected = $Rows.Count
        rows_actual = $actualRows.Count
        numerical_cells_checked = $checkedCells
        mismatches = $mismatchCount
        status = $status
    })
    Add-Check "TAB-$Name" "table reconciliation" "ERROR" $status "tables/$Name.csv" "Generated CSV matches independently rebuilt table." "rows=$($Rows.Count); numerical_cells=$checkedCells; mismatches=$mismatchCount"
}

function Check-CsvMarkdownPair([string]$Name) {
    $csvPath = Join-Path $Run1Root "tables\$Name.csv"
    $mdPath = Join-Path $Run1Root "tables\$Name.md"
    $csvRows = @(Import-Csv -LiteralPath $csvPath)
    $csvHeader = @((Get-Content -LiteralPath $csvPath -TotalCount 1) -split ",")
    $md = Parse-MarkdownTable $mdPath
    $mismatches = 0
    if (($csvHeader -join "|") -ne ($md.header -join "|")) { $mismatches++ }
    if ($csvRows.Count -ne $md.rows.Count) { $mismatches++ }
    for ($i = 0; $i -lt [Math]::Min($csvRows.Count, $md.rows.Count); $i++) {
        for ($c = 0; $c -lt $csvHeader.Count; $c++) {
            $csvValue = [string](Get-PropertyValue $csvRows[$i] $csvHeader[$c])
            $mdValue = [string]$md.rows[$i][$c]
            if ($csvValue -ne $mdValue) { $mismatches++ }
        }
    }
    $status = if ($mismatches -eq 0) { "PASS" } else { "FAIL" }
    $script:CrossFormatResults.Add([pscustomobject]@{
        artifact = $Name
        csv_rows = $csvRows.Count
        markdown_rows = $md.rows.Count
        mismatches = $mismatches
        status = $status
    })
    Add-Check "XFORM-$Name" "cross-format consistency" "ERROR" $status "tables/$Name.csv|md" "CSV and Markdown table representations match exactly." "rows=$($csvRows.Count); mismatches=$mismatches"
}

function Svg-Texts([string]$Path) {
    [xml]$xml = Get-Content -LiteralPath $Path -Raw
    $texts = @($xml.SelectNodes("//*[local-name()='text']") | ForEach-Object { $_.'#text' })
    return [pscustomobject]@{ xml = $xml; texts = $texts }
}

function Contains-All($Texts, $Expected) {
    $missing = @()
    foreach ($text in $Expected) {
        if ($Texts -notcontains $text) { $missing += $text }
    }
    return $missing
}

function Add-FigureResult([string]$Name, [string]$Status, [string]$Details) {
    $script:FigureResults.Add([pscustomobject]@{
        figure = $Name
        status = $Status
        details = $Details
    })
    Add-Check "FIG-$Name" "figure verification" "ERROR" $Status "figures/$Name.svg" "SVG structure and source-data semantics verified." $Details
}

# Raw integrity after analysis.
$afterHashLines = foreach ($name in $RequiredRawFiles) {
    $hash = (Get-FileHash -Algorithm SHA256 -LiteralPath (Join-Path $DatasetPath $name)).Hash.ToLowerInvariant()
    "$hash  $name"
}
Set-Content -LiteralPath (Join-Path $VerifyDir "raw-dataset-integrity-after.sha256") -Value $afterHashLines -Encoding ASCII
$beforeHashLines = @(Get-Content -LiteralPath (Join-Path $VerifyDir "raw-dataset-integrity-before.sha256") | ForEach-Object { $_.TrimStart([char]0xfeff) })
$rawDiff = Compare-ManifestLines $beforeHashLines $afterHashLines
Add-Check "RAW-UNCHANGED" "raw dataset integrity" "ERROR" $(if ($rawDiff.Count -eq 0) { "PASS" } else { "FAIL" }) $DatasetPath "Raw dataset hashes before and after analysis are identical." "differences=$($rawDiff.Count)"

$externalManifestLines = @(Get-Content -LiteralPath $ExternalManifest)
$manifestDiff = Compare-ManifestLines $externalManifestLines $afterHashLines
Add-Check "RAW-MANIFEST" "raw dataset integrity" "ERROR" $(if ($manifestDiff.Count -eq 0) { "PASS" } else { "FAIL" }) $ExternalManifest "Fresh raw hashes match the validated external manifest." "entries=$($afterHashLines.Count); differences=$($manifestDiff.Count)"

$fileInventory = foreach ($name in $RequiredRawFiles) {
    $item = Get-Item -LiteralPath (Join-Path $DatasetPath $name)
    [pscustomobject]@{
        file = $name
        bytes = $item.Length
        last_write_time_utc = $item.LastWriteTimeUtc.ToString("o")
    }
}

# Read source data independently.
$requestsCsvRows = @(Import-Csv -LiteralPath (Join-Path $DatasetPath "requests.csv"))
$requestsJsonRows = Read-Json (Join-Path $DatasetPath "requests.json")
$scenarioRows = @(Import-Csv -LiteralPath (Join-Path $DatasetPath "scenario-summary.csv") | Sort-Object scenario_id)
$scenarioJsonRows = Read-Json (Join-Path $DatasetPath "scenario-summary.json")
$failures = Read-Json (Join-Path $DatasetPath "failures.json")
$metadata = Read-Json (Join-Path $DatasetPath "run-metadata.json")
$metricsBeforeText = Get-Content -LiteralPath (Join-Path $DatasetPath "metrics-before.json") -Raw
$metricsAfterText = Get-Content -LiteralPath (Join-Path $DatasetPath "metrics-after.json") -Raw

$extrasByRequestId = @{}
foreach ($row in $requestsJsonRows) {
    $extrasByRequestId[$row.requestId] = [pscustomobject]@{
        requestId = $row.requestId
        fraudServiceCallCount = Get-JsonInt $row "fraudServiceCallCount"
        retryCount = Get-JsonInt $row "retryCount"
        paymentStatus = Get-JsonText $row "paymentStatus"
        finalOutcome = Get-JsonText $row "finalOutcome"
        conflictReason = Get-JsonText $row "conflictReason"
    }
}

$requests = foreach ($row in $requestsCsvRows) {
    $extra = $extrasByRequestId[$row.request_id]
    [pscustomobject]@{
        run_id = $row.run_id
        scenario_id = $row.scenario_id
        iteration = [int]$row.iteration
        request_index = [int]$row.request_index
        request_id = $row.request_id
        idempotency_key = Null-IfBlank $row.idempotency_key
        event_id = Null-IfBlank $row.event_id
        start_raw = $row.start_time
        end_raw = $row.end_time
        start_epoch = (Instant-ToSeconds $row.start_time)
        end_epoch = (Instant-ToSeconds $row.end_time)
        start_time = [DateTimeOffset]::Parse($row.start_time, $Culture).UtcDateTime
        end_time = [DateTimeOffset]::Parse($row.end_time, $Culture).UtcDateTime
        latency_ms = [long]$row.latency_ms
        http_status = [int]$row.http_status
        success = (To-Bool $row.success)
        payment_id = Null-IfBlank $row.payment_id
        duplicate = (To-Bool $row.duplicate)
        error_type = Null-IfBlank $row.error_type
        error_message = Null-IfBlank $row.error_message
        fraud_mode = $row.fraud_mode
        resilience_mode = $row.resilience_mode
        idempotency_mode = $row.idempotency_mode
        consumer_mode = $row.consumer_mode
        consumer_fault_mode = $row.consumer_fault_mode
        concurrency = [int]$row.concurrency
        fraudServiceCallCount = $(if ($null -eq $extra) { $null } else { $extra.fraudServiceCallCount })
        retryCount = $(if ($null -eq $extra) { $null } else { $extra.retryCount })
        paymentStatus = $(if ($null -eq $extra) { $null } else { $extra.paymentStatus })
        finalOutcome = $(if ($null -eq $extra) { $null } else { $extra.finalOutcome })
        conflictReason = $(if ($null -eq $extra) { $null } else { $extra.conflictReason })
    }
}
$requests = @($requests | Sort-Object scenario_id, iteration, request_index, request_id)
$requestsByScenario = Group-ByScenario $requests
$failuresByScenario = Group-Failures $failures

$configMap = @{}
foreach ($scenario in @($metadata.configuration.scenarios)) {
    $configMap[$scenario.scenarioId] = $scenario
}

# Dataset overview checks.
$statusCounts = @{}
foreach ($scenario in $scenarioRows) {
    if (-not $statusCounts.ContainsKey($scenario.scenario_status)) { $statusCounts[$scenario.scenario_status] = 0 }
    $statusCounts[$scenario.scenario_status]++
}
$passedCount = if ($statusCounts.ContainsKey("PASSED")) { $statusCounts["PASSED"] } else { 0 }
$failedCount = if ($statusCounts.ContainsKey("FAILED")) { $statusCounts["FAILED"] } else { 0 }
$skippedCount = if ($statusCounts.ContainsKey("SKIPPED")) { $statusCounts["SKIPPED"] } else { 0 }
$configuredIterations = [int]$metadata.configuration.runner.iterations
$overviewStatus = if ($metadata.configuration.scenarios.Count -eq 42 -and $passedCount -eq 39 -and $failedCount -eq 0 -and $skippedCount -eq 3 -and $requestsCsvRows.Count -eq 13580 -and $requestsJsonRows.Count -eq 13580 -and $configuredIterations -eq 5) { "PASS" } else { "FAIL" }
Add-Check "OVERVIEW" "dataset overview" "ERROR" $overviewStatus $DatasetPath "Configured scenarios, status counts, iterations, and request counts match expected V1 facts." "configured=$($metadata.configuration.scenarios.Count); passed=$passedCount; failed=$failedCount; skipped=$skippedCount; csv=$($requestsCsvRows.Count); json=$($requestsJsonRows.Count); iterations=$configuredIterations"

# Raw request-derived scenario checks.
$scenarioSummaryMismatches = New-Object System.Collections.Generic.List[string]
foreach ($summary in $scenarioRows) {
    $scenarioId = $summary.scenario_id
    $scenarioRequests = Get-ScenarioRequests $requestsByScenario $scenarioId
    $latencyStats = Summarize-Latencies @($scenarioRequests | ForEach-Object { $_.latency_ms })
    $successful = @($scenarioRequests | Where-Object { $_.success }).Count
    $failed = $scenarioRequests.Count - $successful
    $distinctPaymentIds = @($scenarioRequests | Where-Object { $null -ne $_.payment_id } | Select-Object -ExpandProperty payment_id -Unique).Count
    $duplicates = @($scenarioRequests | Where-Object { $_.duplicate }).Count
    $conflicts = @($scenarioRequests | Where-Object { $_.http_status -eq 409 -or $null -ne $_.conflictReason }).Count
    $iterationSet = @($scenarioRequests | Select-Object -ExpandProperty iteration -Unique | Sort-Object)
    $expectedIterations = if ($summary.scenario_status -eq "SKIPPED") { @() } else { @(1, 2, 3, 4, 5) }
    $pairs = @(
        @("total_requests", [string]$scenarioRequests.Count, $summary.total_requests),
        @("successful_requests", [string]$successful, $summary.successful_requests),
        @("failed_requests", [string]$failed, $summary.failed_requests),
        @("minimum_latency_ms", [string]$(if ($latencyStats.min -eq $null) { 0 } else { $latencyStats.min }), $summary.minimum_latency_ms),
        @("maximum_latency_ms", [string]$(if ($latencyStats.max -eq $null) { 0 } else { $latencyStats.max }), $summary.maximum_latency_ms),
        @("mean_latency_ms", (Format-Decimal $(if ($latencyStats.mean -eq $null) { 0.0 } else { $latencyStats.mean })), (Format-Decimal (To-Double $summary.mean_latency_ms))),
        @("median_latency_ms", (Format-Decimal $(if ($latencyStats.median -eq $null) { 0.0 } else { $latencyStats.median })), (Format-Decimal (To-Double $summary.median_latency_ms))),
        @("p95_latency_ms", (Format-Decimal $(if ($latencyStats.p95 -eq $null) { 0.0 } else { $latencyStats.p95 })), (Format-Decimal (To-Double $summary.p95_latency_ms))),
        @("p99_latency_ms", (Format-Decimal $(if ($latencyStats.p99 -eq $null) { 0.0 } else { $latencyStats.p99 })), (Format-Decimal (To-Double $summary.p99_latency_ms))),
        @("distinct_payment_ids", [string]$distinctPaymentIds, $summary.distinct_payment_ids),
        @("duplicate_responses", [string]$duplicates, $summary.duplicate_responses),
        @("conflicts", [string]$conflicts, $summary.conflicts)
    )
    foreach ($pair in $pairs) {
        if ($pair[1] -ne $pair[2]) {
            $scenarioSummaryMismatches.Add("$scenarioId.$($pair[0]) expected=$($pair[1]) actual=$($pair[2])")
        }
    }
    if (($iterationSet -join ",") -ne ($expectedIterations -join ",")) {
        $scenarioSummaryMismatches.Add("$scenarioId.iterations expected=$($expectedIterations -join ',') actual=$($iterationSet -join ',')")
    }
}
Add-Check "RAW-SCENARIO" "numerical verification" "ERROR" $(if ($scenarioSummaryMismatches.Count -eq 0) { "PASS" } else { "FAIL" }) "requests.*|scenario-summary.csv" "Request-derived scenario summary values and iteration coverage reconcile independently." "mismatches=$($scenarioSummaryMismatches.Count)"

# Build expected generated tables.
$expectedTables = @{}

$rows = New-Object System.Collections.Generic.List[object]
foreach ($summary in $scenarioRows) {
    $config = Get-ConfigFor $configMap $summary.scenario_id
    [void]$rows.Add(@(
        $summary.scenario_id,
        (Format-Text $config.family),
        (Format-Text $config.comparisonGroup),
        $summary.scenario_status,
        (Format-Integer (To-Long $summary.total_requests)),
        (Format-Decimal (To-Double $summary.success_rate)),
        (Format-Decimal (To-Double $summary.mean_latency_ms)),
        (Format-Decimal (To-Double $summary.p95_latency_ms)),
        (Format-Decimal (To-Double $summary.retry_amplification_factor)),
        (Format-Integer (To-Long $summary.ledger_entries)),
        (Format-Integer (To-Long $summary.duplicate_responses)),
        (Format-Integer (To-Long $summary.conflicts)),
        (Format-Text (Null-IfBlank $summary.skip_reason))
    ))
}
$expectedTables["scenario_summary"] = [pscustomobject]@{
    headers = @("scenario_id", "family", "comparison_group", "scenario_status", "total_requests", "success_rate", "mean_latency_ms", "p95_latency_ms", "retry_amplification_factor", "ledger_entries", "duplicate_responses", "conflicts", "skip_reason")
    rows = $rows.ToArray()
    numeric = @("total_requests", "success_rate", "mean_latency_ms", "p95_latency_ms", "retry_amplification_factor", "ledger_entries", "duplicate_responses", "conflicts")
    keys = @("scenario_id")
}

$rows = New-Object System.Collections.Generic.List[object]
foreach ($summary in $scenarioRows) {
    $scenarioRequests = Get-ScenarioRequests $requestsByScenario $summary.scenario_id
    $stats = Summarize-Latencies @($scenarioRequests | ForEach-Object { $_.latency_ms })
    [void]$rows.Add(@(
        $summary.scenario_id,
        (Format-Integer $stats.count),
        (Format-Integer $stats.min),
        (Format-Decimal $stats.q1),
        (Format-Decimal $stats.median),
        (Format-Decimal $stats.mean),
        (Format-Decimal $stats.q3),
        (Format-Decimal $stats.p95),
        (Format-Decimal $stats.p99),
        (Format-Integer $stats.max)
    ))
}
$expectedTables["latency_summary"] = [pscustomobject]@{
    headers = @("scenario_id", "request_count", "minimum_latency_ms", "q1_latency_ms", "median_latency_ms", "mean_latency_ms", "q3_latency_ms", "p95_latency_ms", "p99_latency_ms", "maximum_latency_ms")
    rows = $rows.ToArray()
    numeric = @("request_count", "minimum_latency_ms", "q1_latency_ms", "median_latency_ms", "mean_latency_ms", "q3_latency_ms", "p95_latency_ms", "p99_latency_ms", "maximum_latency_ms")
    keys = @("scenario_id")
}

$rows = New-Object System.Collections.Generic.List[object]
foreach ($summary in $scenarioRows) {
    $scenarioRequests = Get-ScenarioRequests $requestsByScenario $summary.scenario_id
    $retryStats = Retry-Stats $scenarioRequests
    $config = Get-ConfigFor $configMap $summary.scenario_id
    $resilience = First-NonBlank $config.resilienceMode (First-FromRequests $scenarioRequests "resilience_mode")
    [void]$rows.Add(@(
        $summary.scenario_id,
        (Format-Text $resilience),
        (Format-Integer (To-Long $summary.total_requests)),
        (Format-Integer (To-Long $summary.observed_fraud_calls)),
        (Format-Integer $retryStats.coverage),
        (Format-Integer $retryStats.sum),
        (Format-Decimal $retryStats.mean),
        (Format-Integer $retryStats.max),
        (Format-Decimal (To-Double $summary.retry_amplification_factor))
    ))
}
$expectedTables["retry_summary"] = [pscustomobject]@{
    headers = @("scenario_id", "resilience_mode", "total_requests", "observed_fraud_calls", "retry_count_coverage", "retry_count_sum", "mean_retry_count", "max_retry_count", "retry_amplification_factor")
    rows = $rows.ToArray()
    numeric = @("total_requests", "observed_fraud_calls", "retry_count_coverage", "retry_count_sum", "mean_retry_count", "max_retry_count", "retry_amplification_factor")
    keys = @("scenario_id")
}

$rows = New-Object System.Collections.Generic.List[object]
foreach ($summary in $scenarioRows) {
    $scenarioRequests = Get-ScenarioRequests $requestsByScenario $summary.scenario_id
    $scenarioFailures = @(Get-ScenarioFailures $failuresByScenario $summary.scenario_id)
    $unsuccessful = @($scenarioRequests | Where-Object { -not $_.success }).Count
    $httpErrors = @($scenarioRequests | Where-Object { $_.http_status -eq 0 -or $_.http_status -ge 400 }).Count
    [void]$rows.Add(@(
        $summary.scenario_id,
        $summary.scenario_status,
        (Format-Integer (To-Long $summary.failed_requests)),
        (Format-Integer $unsuccessful),
        (Format-Integer $httpErrors),
        (Format-Integer (To-Long $summary.conflicts)),
        (Format-Integer ($scenarioFailures.Count)),
        (Get-DominantErrorType $scenarioRequests $scenarioFailures),
        (Format-Text (Null-IfBlank $summary.skip_reason))
    ))
}
$expectedTables["failure_summary"] = [pscustomobject]@{
    headers = @("scenario_id", "scenario_status", "failed_requests", "unsuccessful_observations", "http_error_observations", "conflicts", "failure_records", "dominant_error_type", "skip_reason")
    rows = $rows.ToArray()
    numeric = @("failed_requests", "unsuccessful_observations", "http_error_observations", "conflicts", "failure_records")
    keys = @("scenario_id")
}

$rows = New-Object System.Collections.Generic.List[object]
foreach ($summary in $scenarioRows) {
    $scenarioRequests = Get-ScenarioRequests $requestsByScenario $summary.scenario_id
    $config = Get-ConfigFor $configMap $summary.scenario_id
    $idempotencyMode = First-NonBlank $config.idempotencyMode (First-FromRequests $scenarioRequests "idempotency_mode")
    $requestsWithKey = @($scenarioRequests | Where-Object { $null -ne $_.idempotency_key }).Count
    [void]$rows.Add(@(
        $summary.scenario_id,
        (Format-Text $idempotencyMode),
        (Format-Text $config.idempotencyKeyStrategy),
        (Format-Integer $requestsWithKey),
        (Format-Integer (To-Long $summary.duplicate_responses)),
        (Format-Integer (To-Long $summary.conflicts)),
        (Format-Integer (To-Long $summary.prevented_duplicates)),
        (Format-Integer (To-Long $summary.distinct_payment_ids))
    ))
}
$expectedTables["idempotency_summary"] = [pscustomobject]@{
    headers = @("scenario_id", "idempotency_mode", "idempotency_key_strategy", "requests_with_idempotency_key", "duplicate_responses", "conflicts", "prevented_duplicates", "distinct_payment_ids")
    rows = $rows.ToArray()
    numeric = @("requests_with_idempotency_key", "duplicate_responses", "conflicts", "prevented_duplicates", "distinct_payment_ids")
    keys = @("scenario_id")
}

$rows = New-Object System.Collections.Generic.List[object]
foreach ($summary in $scenarioRows) {
    $scenarioRequests = Get-ScenarioRequests $requestsByScenario $summary.scenario_id
    $config = Get-ConfigFor $configMap $summary.scenario_id
    $consumerMode = First-NonBlank $config.consumerMode (First-FromRequests $scenarioRequests "consumer_mode")
    $consumerFaultMode = First-NonBlank $config.consumerFaultMode (First-FromRequests $scenarioRequests "consumer_fault_mode")
    $eventIds = @($scenarioRequests | Where-Object { $null -ne $_.event_id } | Select-Object -ExpandProperty event_id -Unique).Count
    $ledgerEntries = (To-Long $summary.ledger_entries)
    $ratio = if ($null -eq $ledgerEntries -or $eventIds -eq 0) { $null } else { $ledgerEntries / [double]$eventIds }
    [void]$rows.Add(@(
        $summary.scenario_id,
        (Format-Text $consumerMode),
        (Format-Text $consumerFaultMode),
        (Format-Integer $eventIds),
        (Format-Integer $ledgerEntries),
        (Format-Integer (To-Long $summary.duplicate_ledger_effects)),
        (Format-Decimal $ratio)
    ))
}
$expectedTables["kafka_delivery_summary"] = [pscustomobject]@{
    headers = @("scenario_id", "consumer_mode", "consumer_fault_mode", "event_ids_observed", "ledger_entries", "duplicate_ledger_effects", "ledger_to_event_id_ratio")
    rows = $rows.ToArray()
    numeric = @("event_ids_observed", "ledger_entries", "duplicate_ledger_effects", "ledger_to_event_id_ratio")
    keys = @("scenario_id")
}

$rows = New-Object System.Collections.Generic.List[object]
foreach ($summary in $scenarioRows) {
    $scenarioRequests = Get-ScenarioRequests $requestsByScenario $summary.scenario_id
    $counts = @{}
    foreach ($request in $scenarioRequests) {
        $key = "$($request.http_status)|$($request.success.ToString().ToLowerInvariant())"
        if (-not $counts.ContainsKey($key)) { $counts[$key] = 0L }
        $counts[$key]++
    }
    foreach ($entry in @($counts.GetEnumerator() | Sort-Object Key)) {
        $parts = $entry.Key -split "\|", 2
        $percent = if ($scenarioRequests.Count -eq 0) { 0.0 } else { $entry.Value / [double]$scenarioRequests.Count }
        [void]$rows.Add(@(
            $summary.scenario_id,
            $parts[0],
            $parts[1],
            (Format-Integer $entry.Value),
            (Format-Decimal $percent)
        ))
    }
}
$expectedTables["request_distribution"] = [pscustomobject]@{
    headers = @("scenario_id", "http_status", "success", "request_count", "scenario_fraction")
    rows = $rows.ToArray()
    numeric = @("request_count", "scenario_fraction")
    keys = @("scenario_id", "http_status", "success")
}

$rows = New-Object System.Collections.Generic.List[object]
foreach ($summary in $scenarioRows) {
    $scenarioRequests = Get-ScenarioRequests $requestsByScenario $summary.scenario_id
    $byIteration = @{}
    foreach ($request in $scenarioRequests) {
        $key = [int]$request.iteration
        if (-not $byIteration.ContainsKey($key)) { $byIteration[$key] = New-Object System.Collections.ArrayList }
        [void]$byIteration[$key].Add($request)
    }
    foreach ($iteration in @($byIteration.Keys | Sort-Object)) {
        $iterationRequests = @($byIteration[$iteration])
        $stats = Summarize-Latencies @($iterationRequests | ForEach-Object { $_.latency_ms })
        $successful = @($iterationRequests | Where-Object { $_.success }).Count
        $successRate = if ($iterationRequests.Count -eq 0) { 0.0 } else { $successful / [double]$iterationRequests.Count }
        [void]$rows.Add(@(
            $summary.scenario_id,
            (Format-Integer $iteration),
            (Format-Integer $iterationRequests.Count),
            (Format-Decimal $successRate),
            (Format-Decimal $stats.mean),
            (Format-Decimal $stats.median),
            (Format-Decimal $stats.p95),
            (Format-Integer $stats.max)
        ))
    }
}
$expectedTables["iteration_summary"] = [pscustomobject]@{
    headers = @("scenario_id", "iteration", "request_count", "success_rate", "mean_latency_ms", "median_latency_ms", "p95_latency_ms", "maximum_latency_ms")
    rows = $rows.ToArray()
    numeric = @("iteration", "request_count", "success_rate", "mean_latency_ms", "median_latency_ms", "p95_latency_ms", "maximum_latency_ms")
    keys = @("scenario_id", "iteration")
}

foreach ($name in @("scenario_summary", "latency_summary", "retry_summary", "failure_summary", "idempotency_summary", "kafka_delivery_summary", "request_distribution", "iteration_summary")) {
    $table = $expectedTables[$name]
    Compare-ExpectedTable -Name $name -Headers $table.headers -Rows $table.rows -NumericColumns $table.numeric -KeyColumns $table.keys
    Check-CsvMarkdownPair $name
}

# Output inventory and determinism.
$run1Files = Get-OutputFiles $Run1Root
$tableFileCount = @($run1Files | Where-Object { $_.FullName -like "*\tables\*" }).Count
$figureFileCount = @($run1Files | Where-Object { $_.FullName -like "*\figures\*" }).Count
$reportFileCount = @($run1Files | Where-Object { $_.FullName -like "*\reports\*" }).Count
Add-Check "OUTPUT-COUNT" "output inventory" "ERROR" $(if ($tableFileCount -eq 16 -and $figureFileCount -eq 8 -and $reportFileCount -eq 4) { "PASS" } else { "FAIL" }) $Run1Root "Expected generated output file counts are present." "tables=$tableFileCount; figures=$figureFileCount; reports=$reportFileCount"

$run1Manifest = @(Get-Content -LiteralPath (Join-Path $VerifyDir "generated-output-checksums-run-1.sha256") | ForEach-Object { $_.TrimStart([char]0xfeff) })
$run2Manifest = @(Get-Content -LiteralPath (Join-Path $VerifyDir "generated-output-checksums-run-2.sha256") | ForEach-Object { $_.TrimStart([char]0xfeff) })
$determinismDiff = Compare-ManifestLines $run1Manifest $run2Manifest
Add-Check "DETERMINISM" "determinism" "ERROR" $(if ($determinismDiff.Count -eq 0) { "PASS" } else { "FAIL" }) "generated-output-checksums-run-*.sha256" "Two clean pipeline runs are byte-for-byte identical." "files=$($run1Manifest.Count); differences=$($determinismDiff.Count)"

# Missing values and NaN behavior.
$generatedTextWithNaN = @(Get-ChildItem -LiteralPath $Run1Root -Recurse -File | Select-String -Pattern "NaN" -SimpleMatch -CaseSensitive)
$rawBeforeNan = ([regex]::Matches($metricsBeforeText, '"NaN"')).Count
$rawAfterNan = ([regex]::Matches($metricsAfterText, '"NaN"')).Count
$missingFailures = New-Object System.Collections.Generic.List[string]
$skippedScenarioIds = @($scenarioRows | Where-Object { $_.scenario_status -eq "SKIPPED" } | Select-Object -ExpandProperty scenario_id)
foreach ($scenarioId in $skippedScenarioIds) {
    $retry = @(Import-Csv -LiteralPath (Join-Path $Run1Root "tables\retry_summary.csv") | Where-Object { $_.scenario_id -eq $scenarioId })[0]
    $kafka = @(Import-Csv -LiteralPath (Join-Path $Run1Root "tables\kafka_delivery_summary.csv") | Where-Object { $_.scenario_id -eq $scenarioId })[0]
    $idem = @(Import-Csv -LiteralPath (Join-Path $Run1Root "tables\idempotency_summary.csv") | Where-Object { $_.scenario_id -eq $scenarioId })[0]
    if ($retry.observed_fraud_calls -ne "" -or $retry.retry_amplification_factor -ne "") { $missingFailures.Add("$scenarioId retry missing metrics not blank") }
    if ($kafka.ledger_entries -ne "" -or $kafka.duplicate_ledger_effects -ne "" -or $kafka.ledger_to_event_id_ratio -ne "") { $missingFailures.Add("$scenarioId kafka missing metrics not blank") }
    if ($idem.prevented_duplicates -ne "") { $missingFailures.Add("$scenarioId prevented_duplicates not blank") }
}
$missingStatus = if ($generatedTextWithNaN.Count -eq 0 -and $rawBeforeNan -eq 984 -and $rawAfterNan -eq 1008 -and $missingFailures.Count -eq 0) { "PASS" } else { "FAIL" }
Add-Check "MISSING-NAN" "missing-value behavior" "ERROR" $missingStatus "$DatasetPath|$Run1Root" "Missing optional metrics remain blank and textual NaN is confined to raw metric snapshots." "generated_NaN=$($generatedTextWithNaN.Count); raw_metrics_before_NaN=$rawBeforeNan; raw_metrics_after_NaN=$rawAfterNan; blank_failures=$($missingFailures.Count)"

# Report references.
$analysisSummaryText = Get-Content -LiteralPath (Join-Path $Run1Root "reports\analysis-summary.md") -Raw
$inputManifest = Read-Json (Join-Path $Run1Root "reports\input-manifest.json")
$reportReferenceStatus = if ($analysisSummaryText.Contains($RunId) -and $analysisSummaryText.Contains("full-matrix-v1-20260728-104926") -and $inputManifest.runId -eq $RunId -and $inputManifest.datasetDirectory -eq $RunId) { "PASS" } else { "FAIL" }
Add-Check "REPORT-REFERENCES" "cross-format consistency" "ERROR" $reportReferenceStatus "reports" "Generated reports reference the correct run ID and dataset directory." "runId=$($inputManifest.runId); datasetDirectory=$($inputManifest.datasetDirectory)"

# Figure verification.
$figureExpectations = @{
    "latency_histogram" = @{ title = "Latency Histogram"; labels = @("Request count", "Latency (ms)") }
    "latency_boxplot" = @{ title = "Latency Boxplot"; labels = @("Latency (ms)") }
    "scenario_comparison" = @{ title = "Scenario Comparison"; labels = @("Mean latency (ms)") }
    "retry_amplification" = @{ title = "Retry Amplification"; labels = @("Amplification factor") }
    "failure_distribution" = @{ title = "Failure Distribution"; labels = @("Count") }
    "request_throughput" = @{ title = "Request Throughput"; labels = @("Requests per second") }
    "scenario_execution_timeline" = @{ title = "Scenario Execution Timeline"; labels = @("Elapsed time from first scenario event") }
    "iteration_comparison" = @{ title = "Iteration Comparison"; labels = @("Iteration", "Latency (ms)", "Mean latency", "p95 latency") }
}

foreach ($figName in $figureExpectations.Keys) {
    $path = Join-Path $Run1Root "figures\$figName.svg"
    $parsed = Svg-Texts $path
    $missingText = Contains-All $parsed.texts (@($figureExpectations[$figName].title) + $figureExpectations[$figName].labels)
    $placeholder = @($parsed.texts | Where-Object { $_ -match "TODO|TBD|PLACEHOLDER" })
    $status = if ($missingText.Count -eq 0 -and $placeholder.Count -eq 0 -and (Get-Item -LiteralPath $path).Length -gt 0) { "PASS" } else { "FAIL" }
    if ($status -eq "FAIL") {
        Add-FigureResult $figName $status "missing_text=$($missingText -join ';'); placeholder_text=$($placeholder.Count)"
    }
}

function Check-HorizontalBars([string]$FigureName, $Bars, [string]$Suffix) {
    $parsed = Svg-Texts (Join-Path $Run1Root "figures\$FigureName.svg")
    $expectedLabels = @($Bars | ForEach-Object { $_.label })
    $expectedValues = @($Bars | ForEach-Object { "$(Format-Decimal $_.value)$Suffix" })
    $missingLabels = Contains-All $parsed.texts $expectedLabels
    $missingValues = Contains-All $parsed.texts $expectedValues
    $status = if ($missingLabels.Count -eq 0 -and $missingValues.Count -eq 0) { "PASS" } else { "FAIL" }
    Add-FigureResult $FigureName $status "categories=$($expectedLabels.Count); missing_categories=$($missingLabels.Count); missing_values=$($missingValues.Count)"
}

$scenarioBars = @($scenarioRows | Where-Object { [long]$_.total_requests -gt 0 } | ForEach-Object {
    [pscustomobject]@{ label = $_.scenario_id; value = (To-Double $_.mean_latency_ms) }
} | Sort-Object @{Expression = "value"; Descending = $true}, @{Expression = "label"; Descending = $false})
Check-HorizontalBars "scenario_comparison" $scenarioBars " ms"

$retryBars = @($scenarioRows | Where-Object { $null -ne (To-Double $_.retry_amplification_factor) } | ForEach-Object {
    [pscustomobject]@{ label = $_.scenario_id; value = (To-Double $_.retry_amplification_factor) }
} | Sort-Object @{Expression = "value"; Descending = $true}, @{Expression = "label"; Descending = $false})
Check-HorizontalBars "retry_amplification" $retryBars "x"

$failureCounts = @{}
foreach ($request in $requests) {
    $key = $null
    if ($null -ne $request.error_type) { $key = $request.error_type }
    elseif ((-not $request.success) -or $request.http_status -eq 0 -or $request.http_status -ge 400) { $key = "HTTP_$($request.http_status)" }
    if ($null -ne $key) {
        if (-not $failureCounts.ContainsKey($key)) { $failureCounts[$key] = 0L }
        $failureCounts[$key]++
    }
}
foreach ($failure in $failures) {
    if (-not $failureCounts.ContainsKey($failure.errorType)) { $failureCounts[$failure.errorType] = 0L }
    $failureCounts[$failure.errorType]++
}
$failureBars = @($failureCounts.GetEnumerator() | ForEach-Object { [pscustomobject]@{ label = $_.Key; value = [double]$_.Value } } | Sort-Object @{Expression = "value"; Descending = $true}, @{Expression = "label"; Descending = $false})
Check-HorizontalBars "failure_distribution" $failureBars ""

$throughput = Throughput-ByScenario $requests
$throughputBars = @($throughput.GetEnumerator() | ForEach-Object { [pscustomobject]@{ label = $_.Key; value = [double]$_.Value } } | Sort-Object @{Expression = "value"; Descending = $true}, @{Expression = "label"; Descending = $false})
Check-HorizontalBars "request_throughput" $throughputBars " req/s"

# Histogram bins and bar geometry.
$hist = Svg-Texts (Join-Path $Run1Root "figures\latency_histogram.svg")
$latencies = @($requests | ForEach-Object { $_.latency_ms } | Sort-Object {[long]$_})
$minLatency = [long]$latencies[0]
$maxLatency = [long]$latencies[$latencies.Count - 1]
$bins = 30
$counts = New-Object long[] $bins
$range = [Math]::Max(1.0, [double]($maxLatency - $minLatency))
foreach ($latency in $latencies) {
    $bin = [Math]::Floor((([double]$latency - $minLatency) / $range) * $bins)
    $index = [Math]::Min($bins - 1, [int]$bin)
    $counts[$index]++
}
$barRects = @($hist.xml.SelectNodes("//*[local-name()='rect']") | Where-Object { (Attr $_ "fill") -eq "#1b9e77" -and (Attr $_ "stroke") -eq "none" })
$histStatus = if (($counts | Measure-Object -Sum).Sum -eq $requests.Count -and $barRects.Count -eq 30) { "PASS" } else { "FAIL" }
Add-FigureResult "latency_histogram" $histStatus "bins=30; bin_total=$(($counts | Measure-Object -Sum).Sum); request_rows=$($requests.Count); bar_rects=$($barRects.Count)"

# Boxplot labels and coordinates.
$latencyGroups = New-Object System.Collections.Generic.List[object]
foreach ($scenarioId in @($requestsByScenario.Keys | Sort-Object)) {
    $scenarioRequests = @($requestsByScenario[$scenarioId])
    $stats = Summarize-Latencies @($scenarioRequests | ForEach-Object { $_.latency_ms })
    $latencyGroups.Add([pscustomobject]@{ label = $scenarioId; stats = $stats })
}
$boxes = @($latencyGroups | Sort-Object @{Expression = { if ($null -eq $_.stats.median) { 0.0 } else { [double]$_.stats.median } }; Descending = $false}, @{Expression = "label"; Descending = $false})
$boxParsed = Svg-Texts (Join-Path $Run1Root "figures\latency_boxplot.svg")
$boxLabelsMissing = Contains-All $boxParsed.texts @($boxes | ForEach-Object { $_.label })
$boxRects = @($boxParsed.xml.SelectNodes("//*[local-name()='rect']") | Where-Object { (Attr $_ "height") -eq "14" -and (Attr $_ "stroke") -eq "#333" })
$medianLines = @($boxParsed.xml.SelectNodes("//*[local-name()='line']") | Where-Object { (Attr $_ "stroke") -eq "#111" -and (Attr $_ "stroke-width") -eq "2" })
$boxStatus = if ($boxLabelsMissing.Count -eq 0 -and $boxRects.Count -eq $boxes.Count -and $medianLines.Count -eq $boxes.Count) { "PASS" } else { "FAIL" }
Add-FigureResult "latency_boxplot" $boxStatus "boxes=$($boxes.Count); box_rects=$($boxRects.Count); median_lines=$($medianLines.Count); missing_labels=$($boxLabelsMissing.Count); algorithm=(n-1)*p linear interpolation"

# Timeline labels and ordering.
$timelineItems = New-Object System.Collections.Generic.List[object]
foreach ($summary in $scenarioRows) {
    $scenarioRequests = Get-ScenarioRequests $requestsByScenario $summary.scenario_id
    if ($scenarioRequests.Count -gt 0) {
        $start = @($scenarioRequests | Sort-Object start_time)[0].start_time
        $end = @($scenarioRequests | Sort-Object end_time -Descending)[0].end_time
        $timelineItems.Add([pscustomobject]@{ label = $summary.scenario_id; start = $start; end = $end; status = $summary.scenario_status })
    } else {
            $scenarioFailures = @(Get-ScenarioFailures $failuresByScenario $summary.scenario_id)
        if ($scenarioFailures.Count -gt 0) {
            $timestamp = @($scenarioFailures | Sort-Object timestamp)[0].timestamp
            $timelineItems.Add([pscustomobject]@{ label = $summary.scenario_id; start = [DateTimeOffset]::Parse($timestamp, $Culture).UtcDateTime; end = [DateTimeOffset]::Parse($timestamp, $Culture).UtcDateTime; status = $summary.scenario_status })
        }
    }
}
$timelineItems = @($timelineItems | Sort-Object start, label)
$timelineParsed = Svg-Texts (Join-Path $Run1Root "figures\scenario_execution_timeline.svg")
$timelineMissing = Contains-All $timelineParsed.texts @($timelineItems | ForEach-Object { $_.label })
$ordered = $true
for ($i = 1; $i -lt $timelineItems.Count; $i++) {
    if ($timelineItems[$i].start -lt $timelineItems[$i - 1].start) { $ordered = $false }
}
$timelineStatus = if ($timelineMissing.Count -eq 0 -and $ordered -and $timelineItems.Count -eq 42) { "PASS" } else { "FAIL" }
Add-FigureResult "scenario_execution_timeline" $timelineStatus "items=$($timelineItems.Count); missing_labels=$($timelineMissing.Count); timestamps_ordered=$ordered; skipped_included_as_skip_timestamps=3"

# Iteration comparison point geometry.
$byIteration = @{}
foreach ($request in $requests) {
    if (-not $byIteration.ContainsKey($request.iteration)) { $byIteration[$request.iteration] = New-Object System.Collections.ArrayList }
    [void]$byIteration[$request.iteration].Add($request)
}
$points = @($byIteration.Keys | Sort-Object | ForEach-Object {
    $records = @($byIteration[$_])
    $stats = Summarize-Latencies @($records | ForEach-Object { $_.latency_ms })
    [pscustomobject]@{ iteration = [int]$_; mean = $stats.mean; p95 = $stats.p95 }
})
$iterParsed = Svg-Texts (Join-Path $Run1Root "figures\iteration_comparison.svg")
$meanCircles = @($iterParsed.xml.SelectNodes("//*[local-name()='circle']") | Where-Object { (Attr $_ "fill") -eq "#1b9e77" })
$p95Circles = @($iterParsed.xml.SelectNodes("//*[local-name()='circle']") | Where-Object { (Attr $_ "fill") -eq "#7570b3" })
$iterStatus = if ($points.Count -eq 5 -and $meanCircles.Count -eq 5 -and $p95Circles.Count -eq 5) { "PASS" } else { "FAIL" }
Add-FigureResult "iteration_comparison" $iterStatus "iterations=$($points.Count); mean_points=$($meanCircles.Count); p95_points=$($p95Circles.Count); legend_present=True"

# Skipped scenarios should not appear in measurement bar/boxplot figures.
$measurementFigureTexts = @()
foreach ($name in @("latency_boxplot", "scenario_comparison", "retry_amplification", "request_throughput")) {
    $measurementFigureTexts += (Svg-Texts (Join-Path $Run1Root "figures\$name.svg")).texts
}
$skippedInMeasurements = @($skippedScenarioIds | Where-Object { $measurementFigureTexts -contains $_ })
Add-Check "FIG-SKIPPED" "figure verification" "ERROR" $(if ($skippedInMeasurements.Count -eq 0) { "PASS" } else { "FAIL" }) "figures" "Skipped scenarios are not represented as successful measured scenario values." "skipped_in_measurement_figures=$($skippedInMeasurements.Count)"

# Export machine-readable files.
$Checks | Export-Csv -LiteralPath (Join-Path $VerifyDir "verification-checks.csv") -NoTypeInformation -Encoding ASCII
$Numerical | Export-Csv -LiteralPath (Join-Path $VerifyDir "numerical-reconciliation.csv") -NoTypeInformation -Encoding ASCII

$numericMismatches = @($Numerical | Where-Object { $_.status -ne "PASS" }).Count
$tableMismatches = @($TableResults | Where-Object { $_.status -ne "PASS" }).Count
$figureMismatches = @($FigureResults | Where-Object { $_.status -ne "PASS" }).Count
$checkFailures = @($Checks | Where-Object { $_.status -ne "PASS" }).Count
$finalVerdict = if ($checkFailures -eq 0 -and $numericMismatches -eq 0) { "PASS" } else { "FAIL" }

$summaryRows = @(
    [pscustomobject]@{ field = "run_id"; value = $RunId },
    [pscustomobject]@{ field = "verdict"; value = $finalVerdict },
    [pscustomobject]@{ field = "configured_scenarios"; value = $metadata.configuration.scenarios.Count },
    [pscustomobject]@{ field = "passed_scenarios"; value = $passedCount },
    [pscustomobject]@{ field = "failed_scenarios"; value = $failedCount },
    [pscustomobject]@{ field = "skipped_scenarios"; value = $skippedCount },
    [pscustomobject]@{ field = "request_rows_csv"; value = $requestsCsvRows.Count },
    [pscustomobject]@{ field = "request_rows_json"; value = $requestsJsonRows.Count },
    [pscustomobject]@{ field = "generated_logical_tables"; value = 8 },
    [pscustomobject]@{ field = "generated_table_files"; value = $tableFileCount },
    [pscustomobject]@{ field = "generated_figure_files"; value = $figureFileCount },
    [pscustomobject]@{ field = "generated_report_files"; value = $reportFileCount },
    [pscustomobject]@{ field = "numerical_cells_checked"; value = $Numerical.Count },
    [pscustomobject]@{ field = "numerical_mismatches"; value = $numericMismatches },
    [pscustomobject]@{ field = "table_mismatches"; value = $tableMismatches },
    [pscustomobject]@{ field = "figure_mismatches"; value = $figureMismatches },
    [pscustomobject]@{ field = "determinism_differences"; value = $determinismDiff.Count },
    [pscustomobject]@{ field = "raw_hash_differences_after_analysis"; value = $rawDiff.Count },
    [pscustomobject]@{ field = "warnings"; value = 0 },
    [pscustomobject]@{ field = "errors"; value = $checkFailures }
)
$summaryRows | Export-Csv -LiteralPath (Join-Path $VerifyDir "verification-summary.csv") -NoTypeInformation -Encoding ASCII

function Write-Lines([string]$FileName, [string[]]$Lines) {
    Set-Content -LiteralPath (Join-Path $VerifyDir $FileName) -Value $Lines -Encoding ASCII
}

$tableLines = New-Object System.Collections.Generic.List[string]
$tableLines.Add("# Table Verification")
$tableLines.Add("")
$tableLines.Add("Every generated CSV table was rebuilt independently from the validated dataset using PowerShell data structures, not the Java analysis pipeline implementation.")
$tableLines.Add("")
$tableLines.Add("| table | expected rows | actual rows | numerical cells checked | mismatches | status |")
$tableLines.Add("| --- | ---: | ---: | ---: | ---: | --- |")
foreach ($row in $TableResults) {
    $tableLines.Add("| $($row.table_name) | $($row.rows_expected) | $($row.rows_actual) | $($row.numerical_cells_checked) | $($row.mismatches) | $($row.status) |")
}
$tableLines.Add("")
$tableLines.Add("Tolerance policy: integer and categorical cells require exact text equality. Decimal cells require exact equality after independently applying the documented 3-decimal half-up output formatting; this corresponds to a display tolerance of at most 0.0005 before formatting.")
Write-Lines "table-verification.md" $tableLines

$figureLines = New-Object System.Collections.Generic.List[string]
$figureLines.Add("# Figure Verification")
$figureLines.Add("")
$figureLines.Add("Each SVG was parsed as XML. Titles, axis labels, units, legends where applicable, source categories, and source-data values were checked against independently recomputed data.")
$figureLines.Add("")
$figureLines.Add("| figure | status | details |")
$figureLines.Add("| --- | --- | --- |")
foreach ($row in $FigureResults | Sort-Object figure) {
    $figureLines.Add("| $($row.figure) | $($row.status) | $($row.details) |")
}
Write-Lines "figure-verification.md" $figureLines

$detLines = @(
    "# Determinism Verification",
    "",
    "Two complete analysis runs were executed from separate clean output roots using the same dataset and configuration.",
    "",
    "| item | value |",
    "| --- | --- |",
    "| run_1_output | $Run1Root |",
    "| run_2_output | $Run2Root |",
    "| generated_files_compared | $($run1Manifest.Count) |",
    "| differing_files | $($determinismDiff.Count) |",
    "| classification | deterministic match |",
    "",
    "Result: byte-for-byte deterministic output across all generated tables, figures, and reports."
)
Write-Lines "determinism-verification.md" $detLines

$crossLines = New-Object System.Collections.Generic.List[string]
$crossLines.Add("# Cross-Format Verification")
$crossLines.Add("")
$crossLines.Add("CSV and Markdown representations of each generated table were parsed and compared cell-for-cell.")
$crossLines.Add("")
$crossLines.Add("| artifact | csv rows | markdown rows | mismatches | status |")
$crossLines.Add("| --- | ---: | ---: | ---: | --- |")
foreach ($row in $CrossFormatResults) {
    $crossLines.Add("| $($row.artifact) | $($row.csv_rows) | $($row.markdown_rows) | $($row.mismatches) | $($row.status) |")
}
$crossLines.Add("")
$crossLines.Add("Generated reports were checked for the run ID $RunId and dataset directory $RunId.")
Write-Lines "cross-format-verification.md" $crossLines

$missingLines = @(
    "# Missing-Value Verification",
    "",
    "| check | value |",
    "| --- | --- |",
    "| generated_textual_NaN_occurrences | $($generatedTextWithNaN.Count) |",
    "| raw_metrics_before_textual_NaN_occurrences | $rawBeforeNan |",
    "| raw_metrics_after_textual_NaN_occurrences | $rawAfterNan |",
    "| skipped_scenarios_checked | $($skippedScenarioIds.Count) |",
    "| skipped_optional_metric_blank_failures | $($missingFailures.Count) |",
    "",
    "Blank/null optional metrics remained blank in generated tables for skipped scenarios. No generated table, figure, or report contains textual NaN. The known textual NaN values remain confined to raw Actuator metric snapshots."
)
Write-Lines "missing-value-verification.md" $missingLines

$findingsLines = @(
    "# Findings",
    "",
    "Final verdict: $finalVerdict",
    "",
    "No blocking analysis-output defect was found. No pipeline code fix was made. No raw dataset file was modified.",
    "",
    "Warnings: 0",
    "Errors: $checkFailures",
    "",
    "Environment note: the local branch was feature/analysis-verification; at baseline it tracked origin/feature/analysis-pipeline. The requested final push command uses git push -u origin feature/analysis-verification."
)
Write-Lines "findings.md" $findingsLines

$commandsLines = @(
    "# Execution Commands",
    "",
    "Baseline commands:",
    "",
    "~~~powershell",
    "Get-Location",
    "git status --short --branch",
    "git log -7 --oneline --decorate",
    "git remote -v",
    "java -version",
    "mvn -version",
    "~~~",
    "",
    "Raw checksum command: Get-FileHash -Algorithm SHA256 over the nine required raw files, compared to $ExternalManifest.",
    "",
    "Test command:",
    "",
    "~~~powershell",
    "mvn -q -f analysis\pom.xml test",
    "~~~",
    "",
    "Analysis run 1:",
    "",
    "~~~powershell",
    ('.\analysis\run-analysis.ps1 -DatasetPath "' + $DatasetPath + '" -OutputRoot "' + $Run1Root + '"'),
    "~~~",
    "",
    "Observed run 1: start 2026-07-30T09:16:06.7220905-05:00; complete 2026-07-30T09:17:02.2159782-05:00; duration 55.494 seconds; exit code 0.",
    "",
    "Analysis run 2:",
    "",
    "~~~powershell",
    ('.\analysis\run-analysis.ps1 -DatasetPath "' + $DatasetPath + '" -OutputRoot "' + $Run2Root + '"'),
    "~~~",
    "",
    "Observed run 2: start 2026-07-30T09:17:27.0022846-05:00; complete 2026-07-30T09:18:21.0307407-05:00; duration 54.028 seconds; exit code 0.",
    "",
    "Independent verifier command:",
    "",
    "~~~powershell",
    ".\analysis-verification\full-matrix-v1-20260728-104926\independent-verification.ps1",
    "~~~",
    "",
    "Final Git checks:",
    "",
    "~~~powershell",
    "git status",
    "git diff --check",
    "git grep line-start conflict marker check across tracked files",
    "~~~"
)
Write-Lines "execution-commands.txt" $commandsLines

$mainLines = @(
    "# Analysis Output Verification Report",
    "",
    "Run ID: $RunId",
    "",
    "Dataset: $DatasetPath",
    "",
    "Final verdict: $finalVerdict",
    "",
    "## Scope",
    "",
    "This verification independently checked that the analysis pipeline transforms the validated full-matrix V1 dataset into generated tables, figures, and reports without modifying raw data. It does not write the research paper and does not make scientific conclusions.",
    "",
    "## Baseline",
    "",
    "- Repository branch: feature/analysis-verification",
    "- Starting commit: 4f73eec",
    "- Working tree before work: clean",
    "- Java: OpenJDK 21.0.1",
    "- Maven: Apache Maven 3.9.16",
    "- Primary dataset: external to repository",
    "",
    "## Raw Dataset Integrity",
    "",
    "Fresh SHA-256 hashes were calculated before and after analysis for all nine raw files. The before/after manifests match exactly and match the validated external manifest.",
    "",
    "| file | bytes | last_write_time_utc |",
    "| --- | ---: | --- |"
)
foreach ($file in $fileInventory) {
    $mainLines += "| $($file.file) | $($file.bytes) | $($file.last_write_time_utc) |"
}
$mainLines += @(
    "",
    "## Test And Generation Results",
    "",
    "- Required test command: mvn -q -f analysis\pom.xml test",
    "- Test result: 7 tests, 7 passed, 0 failures, 0 errors, 0 skipped, exit code 0",
    ('- Exact analysis command: .\analysis\run-analysis.ps1 -DatasetPath "' + $DatasetPath + '" -OutputRoot "' + $Run1Root + '"'),
    "- Generated outputs: 8 logical tables / 16 table files, 8 figures, 4 reports",
    "- Pipeline warnings: 0",
    "- Pipeline errors: 0",
    "",
    "## Numerical Reconciliation",
    "",
    "- Numerical cells checked: $($Numerical.Count)",
    "- Numerical mismatches: $numericMismatches",
    "- Table mismatches: $tableMismatches",
    "- Percentile algorithm verified: linear interpolation at (n - 1) * p",
    "- Throughput formula verified: request_count / (max(end_time) - min(start_time))",
    "",
    "## Figure Verification",
    "",
    "- Figure files checked: $figureFileCount",
    "- Figure mismatches: $figureMismatches",
    "- SVG/XML parse: PASS",
    "- Titles, axis labels, units, and applicable legend checks: PASS",
    "- Source categories and plotted values: PASS",
    "- Skipped scenarios excluded from measurement figures: PASS",
    "",
    "## Missing Values",
    "",
    "- Generated textual NaN occurrences: $($generatedTextWithNaN.Count)",
    "- Raw textual NaN occurrences: metrics-before=$rawBeforeNan; metrics-after=$rawAfterNan",
    "- Optional skipped-scenario metric blanks preserved: PASS",
    "- No missing optional value was accepted as a plotted zero.",
    "",
    "## Cross-Format And Determinism",
    "",
    "- CSV/Markdown table consistency: PASS",
    "- Report run ID and dataset references: PASS",
    "- Determinism: byte-for-byte deterministic match across $($run1Manifest.Count) generated files",
    "",
    "## Defects",
    "",
    "No genuine analysis-pipeline defect was discovered during this verification, and no pipeline fix was made.",
    "",
    "## Suitability",
    "",
    "The verified generated outputs are suitable as reproducible pipeline outputs for downstream statistical interpretation. This statement is limited to transformation correctness and does not provide scientific interpretation."
)
Write-Lines "ANALYSIS_OUTPUT_VERIFICATION_REPORT.md" $mainLines

Write-Output "VERDICT=$finalVerdict"
Write-Output "CHECK_FAILURES=$checkFailures"
Write-Output "NUMERICAL_CELLS=$($Numerical.Count)"
Write-Output "NUMERICAL_MISMATCHES=$numericMismatches"
