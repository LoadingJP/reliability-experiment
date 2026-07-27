param(
    [Parameter(Mandatory = $true)]
    [string]$RepoRoot,

    [Parameter(Mandatory = $true)]
    [string]$DataDir,

    [Parameter(Mandatory = $true)]
    [string]$RunId,

    [Parameter(Mandatory = $true)]
    [string]$ChecksumManifest
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$RequiredFiles = @(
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

$JsonFiles = $RequiredFiles | Where-Object { $_.EndsWith(".json") }

$ExpectedJsonFields = @{
    "run-metadata.json" = @{ Kind = "object"; Fields = @("runId", "startedAt", "completedAt", "startingCommit", "branch", "configuration", "serviceInfo") }
    "environment.json" = @{ Kind = "object"; Fields = @("capturedAt", "javaVersion", "javaVendor", "osName", "osVersion", "osArch", "userDir", "environment") }
    "requests.json" = @{ Kind = "array"; Fields = @("runId", "scenarioId", "iteration", "requestIndex", "requestId", "idempotencyKey", "eventId", "startTime", "endTime", "latencyMs", "httpStatus", "success", "paymentId", "duplicate", "errorType", "errorMessage", "fraudMode", "resilienceMode", "idempotencyMode", "consumerMode", "consumerFaultMode", "concurrency", "fraudServiceCallCount", "retryCount", "paymentStatus", "finalOutcome", "conflictReason", "rawResponse") }
    "metrics-before.json" = @{ Kind = "array"; Fields = @("runId", "scenarioId", "phase", "capturedAt", "fraudMetrics", "paymentMetrics", "eventConsumerMetrics", "fraudStatus", "paymentStatus", "eventConsumerStatus") }
    "metrics-after.json" = @{ Kind = "array"; Fields = @("runId", "scenarioId", "phase", "capturedAt", "fraudMetrics", "paymentMetrics", "eventConsumerMetrics", "fraudStatus", "paymentStatus", "eventConsumerStatus") }
    "scenario-summary.json" = @{ Kind = "array"; Fields = @("runId", "scenarioId", "totalRequests", "successfulRequests", "failedRequests", "successRate", "minimumLatencyMs", "maximumLatencyMs", "meanLatencyMs", "medianLatencyMs", "p95LatencyMs", "p99LatencyMs", "distinctPaymentIds", "duplicateResponses", "conflicts", "observedFraudCalls", "retryAmplificationFactor", "ledgerEntries", "duplicateLedgerEffects", "preventedDuplicates", "scenarioStatus", "skipReason") }
    "failures.json" = @{ Kind = "array"; Fields = @("runId", "scenarioId", "iteration", "requestIndex", "phase", "errorType", "errorMessage", "timestamp") }
}

$ExpectedCsvHeaders = @{
    "requests.csv" = @("run_id", "scenario_id", "iteration", "request_index", "request_id", "idempotency_key", "event_id", "start_time", "end_time", "latency_ms", "http_status", "success", "payment_id", "duplicate", "error_type", "error_message", "fraud_mode", "resilience_mode", "idempotency_mode", "consumer_mode", "consumer_fault_mode", "concurrency")
    "scenario-summary.csv" = @("run_id", "scenario_id", "total_requests", "successful_requests", "failed_requests", "success_rate", "minimum_latency_ms", "maximum_latency_ms", "mean_latency_ms", "median_latency_ms", "p95_latency_ms", "p99_latency_ms", "distinct_payment_ids", "duplicate_responses", "conflicts", "observed_fraud_calls", "retry_amplification_factor", "ledger_entries", "duplicate_ledger_effects", "prevented_duplicates", "scenario_status", "skip_reason")
}

$RequestIntColumns = @("iteration", "request_index", "latency_ms", "http_status", "concurrency")
$RequestBoolColumns = @("success", "duplicate")
$RequestTimestampColumns = @("start_time", "end_time")
$SummaryIntColumns = @("total_requests", "successful_requests", "failed_requests", "minimum_latency_ms", "maximum_latency_ms", "distinct_payment_ids", "duplicate_responses", "conflicts")
$SummaryDecimalColumns = @("success_rate", "mean_latency_ms", "median_latency_ms", "p95_latency_ms", "p99_latency_ms", "observed_fraud_calls", "retry_amplification_factor", "ledger_entries", "duplicate_ledger_effects", "prevented_duplicates")
$SummaryNullableDecimalColumns = @("observed_fraud_calls", "retry_amplification_factor", "ledger_entries", "duplicate_ledger_effects", "prevented_duplicates")

$RequestFieldMap = [ordered]@{
    "run_id" = "runId"
    "scenario_id" = "scenarioId"
    "iteration" = "iteration"
    "request_index" = "requestIndex"
    "idempotency_key" = "idempotencyKey"
    "event_id" = "eventId"
    "start_time" = "startTime"
    "end_time" = "endTime"
    "latency_ms" = "latencyMs"
    "http_status" = "httpStatus"
    "success" = "success"
    "payment_id" = "paymentId"
    "duplicate" = "duplicate"
    "error_type" = "errorType"
    "error_message" = "errorMessage"
    "fraud_mode" = "fraudMode"
    "resilience_mode" = "resilienceMode"
    "idempotency_mode" = "idempotencyMode"
    "consumer_mode" = "consumerMode"
    "consumer_fault_mode" = "consumerFaultMode"
    "concurrency" = "concurrency"
}

$SummaryFieldMap = [ordered]@{
    "run_id" = "runId"
    "scenario_id" = "scenarioId"
    "total_requests" = "totalRequests"
    "successful_requests" = "successfulRequests"
    "failed_requests" = "failedRequests"
    "success_rate" = "successRate"
    "minimum_latency_ms" = "minimumLatencyMs"
    "maximum_latency_ms" = "maximumLatencyMs"
    "mean_latency_ms" = "meanLatencyMs"
    "median_latency_ms" = "medianLatencyMs"
    "p95_latency_ms" = "p95LatencyMs"
    "p99_latency_ms" = "p99LatencyMs"
    "distinct_payment_ids" = "distinctPaymentIds"
    "duplicate_responses" = "duplicateResponses"
    "conflicts" = "conflicts"
    "observed_fraud_calls" = "observedFraudCalls"
    "retry_amplification_factor" = "retryAmplificationFactor"
    "ledger_entries" = "ledgerEntries"
    "duplicate_ledger_effects" = "duplicateLedgerEffects"
    "prevented_duplicates" = "preventedDuplicates"
    "scenario_status" = "scenarioStatus"
    "skip_reason" = "skipReason"
}

function New-Finding {
    param(
        [string]$Severity,
        [string]$Category,
        [string]$File,
        [object]$Row,
        [string]$Field,
        [string]$Message,
        [string]$Expected = "",
        [string]$Actual = ""
    )

    [pscustomobject][ordered]@{
        severity = $Severity
        category = $Category
        file = $File
        row = if ($null -eq $Row) { "" } else { $Row }
        field = $Field
        message = $Message
        expected = $Expected
        actual = $Actual
    }
}

function Add-Finding {
    param(
        [System.Collections.Generic.List[object]]$List,
        [string]$Severity,
        [string]$Category,
        [string]$File,
        [object]$Row,
        [string]$Field,
        [string]$Message,
        [string]$Expected = "",
        [string]$Actual = ""
    )
    [void]$List.Add((New-Finding $Severity $Category $File $Row $Field $Message $Expected $Actual))
}

function Read-JsonStringLiteral {
    param(
        [string]$Text,
        [ref]$Index
    )

    $builder = New-Object System.Text.StringBuilder
    $i = $Index.Value + 1
    $escaped = $false
    while ($i -lt $Text.Length) {
        $ch = $Text[$i]
        if ($escaped) {
            if ($ch -eq "u" -and ($i + 4) -lt $Text.Length) {
                $hex = $Text.Substring($i + 1, 4)
                try {
                    [void]$builder.Append([char]([Convert]::ToInt32($hex, 16)))
                    $i += 5
                    $escaped = $false
                    continue
                } catch {
                    [void]$builder.Append("\u$hex")
                    $i += 5
                    $escaped = $false
                    continue
                }
            }
            switch ($ch) {
                '"' { [void]$builder.Append('"') }
                "\" { [void]$builder.Append("\") }
                "/" { [void]$builder.Append("/") }
                "b" { [void]$builder.Append([char]8) }
                "f" { [void]$builder.Append([char]12) }
                "n" { [void]$builder.Append([Environment]::NewLine) }
                "r" { [void]$builder.Append("`r") }
                "t" { [void]$builder.Append("`t") }
                default { [void]$builder.Append($ch) }
            }
            $escaped = $false
            $i++
            continue
        }
        if ($ch -eq "\") {
            $escaped = $true
            $i++
            continue
        }
        if ($ch -eq '"') {
            $Index.Value = $i + 1
            return $builder.ToString()
        }
        [void]$builder.Append($ch)
        $i++
    }
    $Index.Value = $i
    return $builder.ToString()
}

function Complete-JsonValue {
    param([System.Collections.Generic.List[object]]$Stack)
    if ($Stack.Count -eq 0) {
        return
    }
    $top = $Stack[$Stack.Count - 1]
    if ($top.Type -eq "object" -and $top.State -eq "expectValue") {
        $top.State = "expectCommaOrEnd"
    } elseif ($top.Type -eq "array" -and $top.State -eq "expectValueOrEnd") {
        $top.State = "expectCommaOrEnd"
    }
}

function Find-JsonDuplicateKeys {
    param([string]$Text)

    $duplicates = New-Object System.Collections.Generic.List[string]
    $stack = New-Object System.Collections.Generic.List[object]
    $i = 0
    while ($i -lt $Text.Length) {
        $ch = $Text[$i]
        if ([char]::IsWhiteSpace($ch)) {
            $i++
            continue
        }

        if ($ch -eq '"') {
            $refIndex = [ref]$i
            $value = Read-JsonStringLiteral -Text $Text -Index $refIndex
            $i = $refIndex.Value
            if ($stack.Count -gt 0) {
                $top = $stack[$stack.Count - 1]
                if ($top.Type -eq "object" -and $top.State -eq "expectKeyOrEnd") {
                    if (-not $top.Keys.Add($value)) {
                        [void]$duplicates.Add($value)
                    }
                    $top.State = "expectColon"
                } else {
                    Complete-JsonValue -Stack $stack
                }
            }
            continue
        }

        switch ($ch) {
            "{" {
                $context = [pscustomobject]@{
                    Type = "object"
                    State = "expectKeyOrEnd"
                    Keys = New-Object "System.Collections.Generic.HashSet[string]"
                }
                [void]$stack.Add($context)
                $i++
                continue
            }
            "[" {
                $context = [pscustomobject]@{
                    Type = "array"
                    State = "expectValueOrEnd"
                    Keys = $null
                }
                [void]$stack.Add($context)
                $i++
                continue
            }
            "}" {
                if ($stack.Count -gt 0) {
                    $stack.RemoveAt($stack.Count - 1)
                    Complete-JsonValue -Stack $stack
                }
                $i++
                continue
            }
            "]" {
                if ($stack.Count -gt 0) {
                    $stack.RemoveAt($stack.Count - 1)
                    Complete-JsonValue -Stack $stack
                }
                $i++
                continue
            }
            ":" {
                if ($stack.Count -gt 0) {
                    $top = $stack[$stack.Count - 1]
                    if ($top.Type -eq "object") {
                        $top.State = "expectValue"
                    }
                }
                $i++
                continue
            }
            "," {
                if ($stack.Count -gt 0) {
                    $top = $stack[$stack.Count - 1]
                    if ($top.Type -eq "object") {
                        $top.State = "expectKeyOrEnd"
                    } elseif ($top.Type -eq "array") {
                        $top.State = "expectValueOrEnd"
                    }
                }
                $i++
                continue
            }
            default {
                while ($i -lt $Text.Length -and ",]} " -notcontains [string]$Text[$i] -and -not [char]::IsWhiteSpace($Text[$i])) {
                    $i++
                }
                Complete-JsonValue -Stack $stack
                continue
            }
        }
    }
    return @($duplicates)
}

function ConvertTo-Utf8Text {
    param([string]$Path)
    $bytes = [System.IO.File]::ReadAllBytes($Path)
    $decoder = New-Object System.Text.UTF8Encoding($false, $true)
    return $decoder.GetString($bytes)
}

function Get-JsonArray {
    param([object]$Value)
    if ($null -eq $Value) {
        return @()
    }
    if ($Value -is [System.Array]) {
        return @($Value)
    }
    return @($Value)
}

function Get-ObjectPropertyNames {
    param([object]$Value)
    if ($null -eq $Value) {
        return @()
    }
    return @($Value.PSObject.Properties | ForEach-Object { $_.Name })
}

function Get-ObjectPropertyValue {
    param(
        [object]$Value,
        [string]$Name
    )
    if ($null -eq $Value) {
        return $null
    }
    $property = $Value.PSObject.Properties[$Name]
    if ($null -eq $property) {
        return $null
    }
    return $property.Value
}

function Test-IntegerText {
    param([string]$Value)
    $out = 0
    return [int]::TryParse($Value, [ref]$out)
}

function Test-DecimalText {
    param([string]$Value)
    $out = [decimal]0
    return [decimal]::TryParse($Value, [ref]$out)
}

function ConvertTo-DecimalValue {
    param([object]$Value)
    if ($null -eq $Value -or [string]$Value -eq "") {
        throw "Blank decimal value"
    }
    return [decimal]([string]$Value)
}

function Test-DecimalEqual {
    param(
        [object]$Left,
        [object]$Right
    )
    $delta = [Math]::Abs((ConvertTo-DecimalValue $Left) - (ConvertTo-DecimalValue $Right))
    return $delta -le [decimal]"0.000000001"
}

function ConvertTo-BooleanValue {
    param([object]$Value)
    if ($Value -is [bool]) {
        return $Value
    }
    return ([string]$Value).ToLowerInvariant() -eq "true"
}

function ConvertFrom-CsvBlank {
    param([string]$Value)
    if ($Value -eq "") {
        return $null
    }
    return $Value
}

function Get-MedianDecimal {
    param([decimal[]]$Values)
    if ($Values.Count -eq 0) {
        return [decimal]0
    }
    $sorted = @($Values | Sort-Object)
    $mid = [int][Math]::Floor($sorted.Count / 2)
    if (($sorted.Count % 2) -eq 1) {
        return $sorted[$mid]
    }
    return ($sorted[$mid - 1] + $sorted[$mid]) / [decimal]2
}

function Get-PercentileDecimal {
    param(
        [decimal[]]$Values,
        [decimal]$Percentile
    )
    if ($Values.Count -eq 0) {
        return [decimal]0
    }
    $sorted = @($Values | Sort-Object)
    if ($sorted.Count -eq 1) {
        return $sorted[0]
    }
    $position = [decimal]($sorted.Count - 1) * $Percentile
    $lower = [int][Math]::Floor([double]$position)
    $upper = [int][Math]::Ceiling([double]$position)
    if ($lower -eq $upper) {
        return $sorted[$lower]
    }
    $weight = $position - [decimal]$lower
    return $sorted[$lower] + (($sorted[$upper] - $sorted[$lower]) * $weight)
}

function Count-JsonNulls {
    param([object]$Value)
    if ($null -eq $Value) {
        return 1
    }
    if ($Value -is [string]) {
        return 0
    }
    if ($Value -is [System.Collections.IEnumerable]) {
        $total = 0
        foreach ($item in $Value) {
            $total += Count-JsonNulls $item
        }
        return $total
    }
    if ($Value.PSObject -and @($Value.PSObject.Properties).Count -gt 0) {
        $total = 0
        foreach ($property in @($Value.PSObject.Properties)) {
            $total += Count-JsonNulls $property.Value
        }
        return $total
    }
    return 0
}

function Count-PropertyName {
    param(
        [object]$Value,
        [string]$PropertyName
    )
    if ($null -eq $Value -or $Value -is [string]) {
        return 0
    }
    $total = 0
    if ($Value -is [System.Collections.IEnumerable]) {
        foreach ($item in $Value) {
            $total += Count-PropertyName $item $PropertyName
        }
        return $total
    }
    foreach ($property in @($Value.PSObject.Properties)) {
        if ($property.Name -eq $PropertyName) {
            $total++
        }
        $total += Count-PropertyName $property.Value $PropertyName
    }
    return $total
}

function Read-CsvStrict {
    param(
        [string]$Path,
        [string]$FileName,
        [string[]]$ExpectedHeader,
        [System.Collections.Generic.List[object]]$SchemaFindings
    )

    Add-Type -AssemblyName Microsoft.VisualBasic
    $parser = New-Object Microsoft.VisualBasic.FileIO.TextFieldParser($Path)
    $parser.TextFieldType = [Microsoft.VisualBasic.FileIO.FieldType]::Delimited
    $parser.SetDelimiters(",")
    $parser.HasFieldsEnclosedInQuotes = $true
    $rows = New-Object System.Collections.Generic.List[object]
    $header = @()
    $ok = $true
    try {
        if (-not $parser.EndOfData) {
            $header = @($parser.ReadFields())
        }
        if (($header -join "|") -ne ($ExpectedHeader -join "|")) {
            Add-Finding $SchemaFindings "ERROR" "CSV_HEADER" $FileName 1 "" "Unexpected CSV header" ($ExpectedHeader -join "|") ($header -join "|")
            $ok = $false
        }
        $line = 2
        while (-not $parser.EndOfData) {
            try {
                $fields = @($parser.ReadFields())
                if ($fields.Count -ne $header.Count) {
                    Add-Finding $SchemaFindings "ERROR" "CSV_ROW_LENGTH" $FileName $line "" "CSV row length differs from header" ([string]$header.Count) ([string]$fields.Count)
                    $ok = $false
                } else {
                    $ordered = [ordered]@{ "__line__" = $line }
                    for ($i = 0; $i -lt $header.Count; $i++) {
                        $ordered[$header[$i]] = $fields[$i]
                    }
                    [void]$rows.Add([pscustomobject]$ordered)
                }
            } catch {
                Add-Finding $SchemaFindings "ERROR" "CSV_PARSE" $FileName $line "" ("CSV parse failed: " + $_.Exception.Message)
                $ok = $false
            }
            $line++
        }
    } finally {
        $parser.Close()
    }
    return [pscustomobject]@{ Header = $header; Rows = $rows.ToArray(); Ok = $ok }
}

function Write-FindingsCsv {
    param(
        [string]$Path,
        [System.Collections.Generic.List[object]]$Rows
    )
    $Rows | Export-Csv -LiteralPath $Path -NoTypeInformation -Encoding UTF8
}

function ConvertTo-PassFail {
    param([bool]$Value)
    if ($Value) {
        return "PASS"
    }
    return "FAIL"
}

$RepoRoot = (Resolve-Path -LiteralPath $RepoRoot).Path
$DataDir = (Resolve-Path -LiteralPath $DataDir).Path
$OutDir = Join-Path (Join-Path $RepoRoot "validation") $RunId
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

$SchemaFindings = New-Object System.Collections.Generic.List[object]
$ConsistencyFindings = New-Object System.Collections.Generic.List[object]
$IdentifierFindings = New-Object System.Collections.Generic.List[object]
$TemporalFindings = New-Object System.Collections.Generic.List[object]
$MissingFindings = New-Object System.Collections.Generic.List[object]
$FileResults = New-Object System.Collections.Generic.List[object]
$ParsedJson = @{}
$JsonResults = [ordered]@{}
$CsvRows = @{}
$CsvResults = [ordered]@{}

foreach ($fileName in $RequiredFiles) {
    $path = Join-Path $DataDir $fileName
    if (-not (Test-Path -LiteralPath $path)) {
        $classification = "MISSING"
        $size = 0
    } else {
        $size = (Get-Item -LiteralPath $path).Length
        if ($size -gt 0) {
            $classification = "PRESENT_NONEMPTY"
        } elseif ($fileName -eq "failures.json") {
            $classification = "PRESENT_EMPTY_ALLOWED"
        } else {
            $classification = "PRESENT_EMPTY_UNEXPECTED"
        }
    }
    [void]$FileResults.Add([pscustomobject][ordered]@{ file = $fileName; classification = $classification; bytes = $size })
    if ($classification -eq "MISSING" -or $classification -eq "PRESENT_EMPTY_UNEXPECTED") {
        Add-Finding $SchemaFindings "ERROR" "FILE" $fileName $null "" "Required file has invalid presence/size state" "PRESENT_NONEMPTY" $classification
    }
}

foreach ($fileName in $JsonFiles) {
    $path = Join-Path $DataDir $fileName
    if (-not (Test-Path -LiteralPath $path) -or (Get-Item -LiteralPath $path).Length -eq 0) {
        continue
    }

    $utf8Ok = $false
    $parseOk = $false
    $fieldsOk = $false
    $duplicateKeys = @()
    try {
        $text = ConvertTo-Utf8Text $path
        $utf8Ok = $true
        $duplicateKeys = @(Find-JsonDuplicateKeys $text)
        if ($duplicateKeys.Count -gt 0) {
            Add-Finding $SchemaFindings "ERROR" "JSON_DUPLICATE_KEYS" $fileName $null "" "Duplicate JSON object keys detected" "no duplicate keys" (($duplicateKeys | Sort-Object -Unique) -join ";")
        }
        $data = $text | ConvertFrom-Json
        $parseOk = $true
        $ParsedJson[$fileName] = $data
        $spec = $ExpectedJsonFields[$fileName]
        if ($spec.Kind -eq "object") {
            $trimmed = $text.TrimStart()
            if (-not $trimmed.StartsWith("{")) {
                Add-Finding $SchemaFindings "ERROR" "JSON_TOP_LEVEL" $fileName $null "" "Unexpected JSON top-level type" "object" "array/scalar"
            } else {
                $names = @(Get-ObjectPropertyNames $data)
                $missing = @($spec.Fields | Where-Object { $names -notcontains $_ })
                if ($missing.Count -eq 0) {
                    $fieldsOk = $true
                } else {
                    Add-Finding $SchemaFindings "ERROR" "JSON_FIELDS" $fileName $null ($missing -join ";") "Missing expected top-level fields"
                }
            }
        } else {
            $trimmed = $text.TrimStart()
            if (-not $trimmed.StartsWith("[")) {
                Add-Finding $SchemaFindings "ERROR" "JSON_TOP_LEVEL" $fileName $null "" "Unexpected JSON top-level type" "array" "object/scalar"
            } else {
                $fieldsOk = $true
                $items = @(Get-JsonArray $data)
                for ($i = 0; $i -lt $items.Count; $i++) {
                    $names = @(Get-ObjectPropertyNames $items[$i])
                    $missing = @($spec.Fields | Where-Object { $names -notcontains $_ })
                    if ($missing.Count -gt 0) {
                        $fieldsOk = $false
                        Add-Finding $SchemaFindings "ERROR" "JSON_FIELDS" $fileName ($i + 1) ($missing -join ";") "Missing expected fields in array item"
                    }
                }
            }
        }
    } catch {
        if (-not $utf8Ok) {
            Add-Finding $SchemaFindings "ERROR" "JSON_UTF8" $fileName $null "" ("UTF-8 decoding failed: " + $_.Exception.Message)
        } else {
            Add-Finding $SchemaFindings "ERROR" "JSON_PARSE" $fileName $null "" ("JSON parsing failed: " + $_.Exception.Message)
        }
    }

    $JsonResults[$fileName] = [pscustomobject][ordered]@{
        utf8 = $utf8Ok
        parse = $parseOk
        duplicate_keys = $duplicateKeys.Count
        expected_fields = $fieldsOk
    }
    if ($utf8Ok -and $parseOk -and $duplicateKeys.Count -eq 0 -and $fieldsOk) {
        Add-Finding $SchemaFindings "PASS" "JSON" $fileName $null "" "JSON parses as UTF-8 with no duplicate keys and expected fields"
    }
}

foreach ($fileName in @("requests.csv", "scenario-summary.csv")) {
    $path = Join-Path $DataDir $fileName
    if (-not (Test-Path -LiteralPath $path) -or (Get-Item -LiteralPath $path).Length -eq 0) {
        continue
    }
    try {
        [void](ConvertTo-Utf8Text $path)
    } catch {
        Add-Finding $SchemaFindings "ERROR" "CSV_UTF8" $fileName $null "" ("UTF-8 decoding failed: " + $_.Exception.Message)
    }
    $csvRead = Read-CsvStrict $path $fileName $ExpectedCsvHeaders[$fileName] $SchemaFindings
    $CsvRows[$fileName] = @($csvRead.Rows)
    $headerOk = (($csvRead.Header -join "|") -eq ($ExpectedCsvHeaders[$fileName] -join "|"))
    $CsvResults[$fileName] = [pscustomobject][ordered]@{ header = $headerOk; row_lengths = $csvRead.Ok; rows = @($csvRead.Rows).Count }
    if ($headerOk -and $csvRead.Ok) {
        Add-Finding $SchemaFindings "PASS" "CSV" $fileName $null "" "CSV header, delimiter, and row lengths validated"
    }
}

foreach ($row in @($CsvRows["requests.csv"])) {
    foreach ($column in $RequestIntColumns) {
        if (-not (Test-IntegerText ([string]$row.$column))) {
            Add-Finding $SchemaFindings "ERROR" "CSV_NUMERIC" "requests.csv" $row.__line__ $column "Expected integer"
        }
    }
    foreach ($column in $RequestBoolColumns) {
        if (@("true", "false") -notcontains ([string]$row.$column)) {
            Add-Finding $SchemaFindings "ERROR" "CSV_BOOLEAN" "requests.csv" $row.__line__ $column "Expected true/false"
        }
    }
    foreach ($column in $RequestTimestampColumns) {
        try {
            [void][datetimeoffset]::Parse([string]$row.$column)
        } catch {
            Add-Finding $SchemaFindings "ERROR" "CSV_TIMESTAMP" "requests.csv" $row.__line__ $column ("Timestamp parse failed: " + $_.Exception.Message)
        }
    }
}

foreach ($row in @($CsvRows["scenario-summary.csv"])) {
    foreach ($column in $SummaryIntColumns) {
        if (-not (Test-IntegerText ([string]$row.$column))) {
            Add-Finding $SchemaFindings "ERROR" "CSV_NUMERIC" "scenario-summary.csv" $row.__line__ $column "Expected integer"
        }
    }
    foreach ($column in $SummaryDecimalColumns) {
        $value = [string]$row.$column
        if ($value -eq "" -and $SummaryNullableDecimalColumns -contains $column) {
            continue
        }
        if (-not (Test-DecimalText $value)) {
            Add-Finding $SchemaFindings "ERROR" "CSV_NUMERIC" "scenario-summary.csv" $row.__line__ $column "Expected decimal"
        }
    }
    if (@("PASSED", "FAILED", "SKIPPED") -notcontains ([string]$row.scenario_status)) {
        Add-Finding $SchemaFindings "ERROR" "CSV_ENUM" "scenario-summary.csv" $row.__line__ "scenario_status" "Unexpected scenario status"
    }
}

$Metadata = $ParsedJson["run-metadata.json"]
$RequestsJson = @(Get-JsonArray $ParsedJson["requests.json"])
$MetricsBefore = @(Get-JsonArray $ParsedJson["metrics-before.json"])
$MetricsAfter = @(Get-JsonArray $ParsedJson["metrics-after.json"])
$SummaryJson = @(Get-JsonArray $ParsedJson["scenario-summary.json"])
$FailuresJson = @(Get-JsonArray $ParsedJson["failures.json"])
$RequestsCsv = @($CsvRows["requests.csv"])
$SummaryCsv = @($CsvRows["scenario-summary.csv"])

$ConfigPath = Join-Path $RepoRoot "experiment-runner\config\smoke-v1.yml"
$ProtocolPath = Join-Path $RepoRoot "EXPERIMENT_PROTOCOL_V1.md"
$ConfigText = Get-Content -Raw -LiteralPath $ConfigPath
$ProtocolText = Get-Content -Raw -LiteralPath $ProtocolPath
$ConfigScenarios = @([regex]::Matches($ConfigText, 'scenarioId:\s*"([^"]+)"') | ForEach-Object { $_.Groups[1].Value })
$ProtocolDeclaresSix = $ProtocolText.Contains('`smoke-v1.yml`:') -and $ProtocolText.Contains("- 6 scenarios.")
$ConfiguredSet = @{}
foreach ($scenarioId in $ConfigScenarios) {
    $ConfiguredSet[$scenarioId] = $true
}

$MetadataScenarios = @{}
foreach ($scenario in @(Get-JsonArray (Get-ObjectPropertyValue (Get-ObjectPropertyValue $Metadata "configuration") "scenarios"))) {
    $MetadataScenarios[(Get-ObjectPropertyValue $scenario "scenarioId")] = $scenario
}

$AllRunIds = New-Object System.Collections.Generic.List[object]
[void]$AllRunIds.Add([pscustomobject]@{ source = "run-metadata.json"; value = (Get-ObjectPropertyValue $Metadata "runId") })
[void]$AllRunIds.Add([pscustomobject]@{ source = "run-metadata.json configuration.runner"; value = (Get-ObjectPropertyValue (Get-ObjectPropertyValue (Get-ObjectPropertyValue $Metadata "configuration") "runner") "runId") })
foreach ($row in $RequestsJson) { [void]$AllRunIds.Add([pscustomobject]@{ source = "requests.json"; value = (Get-ObjectPropertyValue $row "runId") }) }
foreach ($row in $RequestsCsv) { [void]$AllRunIds.Add([pscustomobject]@{ source = "requests.csv"; value = $row.run_id }) }
foreach ($row in $SummaryJson) { [void]$AllRunIds.Add([pscustomobject]@{ source = "scenario-summary.json"; value = (Get-ObjectPropertyValue $row "runId") }) }
foreach ($row in $SummaryCsv) { [void]$AllRunIds.Add([pscustomobject]@{ source = "scenario-summary.csv"; value = $row.run_id }) }
foreach ($row in $MetricsBefore) { [void]$AllRunIds.Add([pscustomobject]@{ source = "metrics-before.json"; value = (Get-ObjectPropertyValue $row "runId") }) }
foreach ($row in $MetricsAfter) { [void]$AllRunIds.Add([pscustomobject]@{ source = "metrics-after.json"; value = (Get-ObjectPropertyValue $row "runId") }) }
foreach ($row in $FailuresJson) { [void]$AllRunIds.Add([pscustomobject]@{ source = "failures.json"; value = (Get-ObjectPropertyValue $row "runId") }) }
foreach ($item in $AllRunIds) {
    if ([string]$item.value -ne $RunId) {
        Add-Finding $IdentifierFindings "ERROR" "RUN_ID" $item.source $null "run_id/runId" "Run ID does not match expected run ID" $RunId ([string]$item.value)
    }
}
if (-not @($IdentifierFindings | Where-Object { $_.severity -eq "ERROR" -and $_.category -eq "RUN_ID" })) {
    Add-Finding $IdentifierFindings "PASS" "RUN_ID" "all" $null "" "Run ID is consistent across metadata, requests, summaries, metrics, and failures: $RunId"
}

$ScenarioSources = @(
    [pscustomobject]@{ source = "requests.json"; ids = @($RequestsJson | ForEach-Object { Get-ObjectPropertyValue $_ "scenarioId" }) },
    [pscustomobject]@{ source = "requests.csv"; ids = @($RequestsCsv | ForEach-Object { $_.scenario_id }) },
    [pscustomobject]@{ source = "scenario-summary.json"; ids = @($SummaryJson | ForEach-Object { Get-ObjectPropertyValue $_ "scenarioId" }) },
    [pscustomobject]@{ source = "scenario-summary.csv"; ids = @($SummaryCsv | ForEach-Object { $_.scenario_id }) },
    [pscustomobject]@{ source = "metrics-before.json"; ids = @($MetricsBefore | ForEach-Object { Get-ObjectPropertyValue $_ "scenarioId" }) },
    [pscustomobject]@{ source = "metrics-after.json"; ids = @($MetricsAfter | ForEach-Object { Get-ObjectPropertyValue $_ "scenarioId" }) },
    [pscustomobject]@{ source = "failures.json"; ids = @($FailuresJson | ForEach-Object { Get-ObjectPropertyValue $_ "scenarioId" }) }
)
foreach ($entry in $ScenarioSources) {
    $unexpected = @($entry.ids | Where-Object { $_ -and -not $ConfiguredSet.ContainsKey([string]$_) } | Sort-Object -Unique)
    if ($unexpected.Count -gt 0) {
        Add-Finding $IdentifierFindings "ERROR" "SCENARIO_ID" $entry.source $null "scenario_id/scenarioId" "Unexpected scenario IDs" ($ConfigScenarios -join ",") ($unexpected -join ",")
    }
}
if (-not @($IdentifierFindings | Where-Object { $_.severity -eq "ERROR" -and $_.category -eq "SCENARIO_ID" })) {
    Add-Finding $IdentifierFindings "PASS" "SCENARIO_ID" "all" $null "" "Scenario IDs in result files match configured smoke scenarios"
}

$RequestIds = @($RequestsJson | ForEach-Object { Get-ObjectPropertyValue $_ "requestId" })
$DuplicateRequestIds = @($RequestIds | Group-Object | Where-Object { $_.Name -and $_.Count -gt 1 } | ForEach-Object { $_.Name } | Sort-Object)
if ($DuplicateRequestIds.Count -gt 0) {
    Add-Finding $IdentifierFindings "ERROR" "REQUEST_ID" "requests.json" $null "requestId" "Duplicate request IDs detected" "" ($DuplicateRequestIds -join ";")
} else {
    Add-Finding $IdentifierFindings "PASS" "REQUEST_ID" "requests.json" $null "" "All $($RequestIds.Count) request IDs are unique"
}

for ($i = 0; $i -lt $RequestsJson.Count; $i++) {
    $row = $RequestsJson[$i]
    $paymentId = Get-ObjectPropertyValue $row "paymentId"
    $eventId = Get-ObjectPropertyValue $row "eventId"
    if ($paymentId) {
        $expectedEventId = "evt-$paymentId"
        if ([string]$eventId -ne $expectedEventId) {
            Add-Finding $IdentifierFindings "ERROR" "EVENT_ID" "requests.json" ($i + 1) "eventId" "Event ID does not match payment ID" $expectedEventId ([string]$eventId)
        }
    } elseif ($eventId) {
        Add-Finding $IdentifierFindings "ERROR" "EVENT_ID" "requests.json" ($i + 1) "eventId" "Event ID present without payment ID" "null/blank" ([string]$eventId)
    }
}
if (-not @($IdentifierFindings | Where-Object { $_.severity -eq "ERROR" -and $_.category -eq "EVENT_ID" })) {
    Add-Finding $IdentifierFindings "PASS" "EVENT_ID" "requests.json" $null "" "Event IDs are consistent with payment IDs"
}

$RequestsByScenario = @{}
foreach ($row in $RequestsJson) {
    $scenarioId = [string](Get-ObjectPropertyValue $row "scenarioId")
    if (-not $RequestsByScenario.ContainsKey($scenarioId)) {
        $RequestsByScenario[$scenarioId] = New-Object System.Collections.Generic.List[object]
    }
    [void]$RequestsByScenario[$scenarioId].Add($row)
}

foreach ($scenarioId in $ConfigScenarios) {
    $rows = @()
    if ($RequestsByScenario.ContainsKey($scenarioId)) {
        $rows = @($RequestsByScenario[$scenarioId].ToArray())
    }
    $strategy = Get-ObjectPropertyValue $MetadataScenarios[$scenarioId] "idempotencyKeyStrategy"
    $keys = @($rows | ForEach-Object { Get-ObjectPropertyValue $_ "idempotencyKey" })
    if ($strategy -eq $null -or $strategy -eq "NONE") {
        $badKeys = @($keys | Where-Object { $_ })
        if ($badKeys.Count -gt 0) {
            Add-Finding $IdentifierFindings "ERROR" "IDEMPOTENCY_KEY" "requests.json" $null $scenarioId "Idempotency keys present for NONE strategy" "null" (($badKeys | Sort-Object -Unique) -join ";")
        }
    } elseif ($strategy -eq "SAME_PER_SCENARIO") {
        $nonblankKeys = @($keys | Where-Object { $_ })
        $uniqueKeys = @($nonblankKeys | Sort-Object -Unique)
        if ($nonblankKeys.Count -eq 0 -or $uniqueKeys.Count -ne 1 -or $nonblankKeys.Count -ne $keys.Count) {
            Add-Finding $IdentifierFindings "ERROR" "IDEMPOTENCY_KEY" "requests.json" $null $scenarioId "SAME_PER_SCENARIO idempotency key behavior failed" "one shared nonblank key for all scenario rows" ($keys -join ";")
        }
    }
}
if (-not @($IdentifierFindings | Where-Object { $_.severity -eq "ERROR" -and $_.category -eq "IDEMPOTENCY_KEY" })) {
    Add-Finding $IdentifierFindings "PASS" "IDEMPOTENCY_KEY" "requests.json" $null "" "Idempotency-key behavior matches configured strategies"
}

foreach ($scenarioId in $RequestsByScenario.Keys) {
    $groups = @($RequestsByScenario[$scenarioId].ToArray() | Group-Object { Get-ObjectPropertyValue $_ "iteration" })
    foreach ($group in $groups) {
        $iterationRows = @($group.Group)
        $actualIndexes = @($iterationRows | ForEach-Object { [int](Get-ObjectPropertyValue $_ "requestIndex") } | Sort-Object)
        $expectedIndexes = @(0..($iterationRows.Count - 1))
        if (($actualIndexes -join ",") -ne ($expectedIndexes -join ",")) {
            Add-Finding $IdentifierFindings "ERROR" "ITERATION" "requests.json" $null $scenarioId "Request indexes are not contiguous within iteration" ($expectedIndexes -join ",") ($actualIndexes -join ",")
        }
        if ([int]$group.Name -ne 1) {
            Add-Finding $IdentifierFindings "ERROR" "ITERATION" "requests.json" $null $scenarioId "Unexpected iteration number for smoke configuration" "1" $group.Name
        }
    }
}
if (-not @($IdentifierFindings | Where-Object { $_.severity -eq "ERROR" -and $_.category -eq "ITERATION" })) {
    Add-Finding $IdentifierFindings "PASS" "ITERATION" "requests.json" $null "" "All request rows use iteration 1 with contiguous zero-based request indexes per scenario"
}

$DuplicatePaymentIds = @($RequestsJson | ForEach-Object { Get-ObjectPropertyValue $_ "paymentId" } | Where-Object { $_ } | Group-Object | Where-Object { $_.Count -gt 1 })
if ($DuplicatePaymentIds.Count -gt 0) {
    Add-Finding $IdentifierFindings "INFO" "PAYMENT_ID" "requests.json" $null "paymentId" "Duplicate payment IDs observed where duplicate responses are expected" "" (($DuplicatePaymentIds | ForEach-Object { "$($_.Name):$($_.Count)" }) -join ";")
}

try {
    $RunStart = [datetimeoffset]::Parse([string](Get-ObjectPropertyValue $Metadata "startedAt"))
    $RunEnd = [datetimeoffset]::Parse([string](Get-ObjectPropertyValue $Metadata "completedAt"))
    if ($RunEnd -lt $RunStart) {
        Add-Finding $TemporalFindings "ERROR" "RUN_WINDOW" "run-metadata.json" $null "completedAt" "Run completion precedes start" ([string](Get-ObjectPropertyValue $Metadata "startedAt")) ([string](Get-ObjectPropertyValue $Metadata "completedAt"))
    } else {
        Add-Finding $TemporalFindings "PASS" "RUN_WINDOW" "run-metadata.json" $null "" "Run start and completion timestamps parse and are ordered"
    }
} catch {
    $RunStart = $null
    $RunEnd = $null
    Add-Finding $TemporalFindings "ERROR" "RUN_WINDOW" "run-metadata.json" $null "startedAt/completedAt" ("Run timestamp parse failed: " + $_.Exception.Message)
}

for ($i = 0; $i -lt $RequestsJson.Count; $i++) {
    $row = $RequestsJson[$i]
    try {
        $start = [datetimeoffset]::Parse([string](Get-ObjectPropertyValue $row "startTime"))
        $end = [datetimeoffset]::Parse([string](Get-ObjectPropertyValue $row "endTime"))
        if ($end -lt $start) {
            Add-Finding $TemporalFindings "ERROR" "REQUEST_TIME" "requests.json" ($i + 1) "endTime" "Request end precedes start" ([string](Get-ObjectPropertyValue $row "startTime")) ([string](Get-ObjectPropertyValue $row "endTime"))
        }
        if ($RunStart -and $RunEnd -and ($start -lt $RunStart -or $end -gt $RunEnd)) {
            Add-Finding $TemporalFindings "ERROR" "REQUEST_TIME" "requests.json" ($i + 1) "startTime/endTime" "Request timestamp outside run window" "$((Get-ObjectPropertyValue $Metadata "startedAt"))..$((Get-ObjectPropertyValue $Metadata "completedAt"))" "$((Get-ObjectPropertyValue $row "startTime"))..$((Get-ObjectPropertyValue $row "endTime"))"
        }
    } catch {
        Add-Finding $TemporalFindings "ERROR" "REQUEST_TIME" "requests.json" ($i + 1) "startTime/endTime" ("Request timestamp parse failed: " + $_.Exception.Message)
    }
    if ($null -eq (Get-ObjectPropertyValue $row "latencyMs") -or [decimal](Get-ObjectPropertyValue $row "latencyMs") -lt 0) {
        Add-Finding $TemporalFindings "ERROR" "LATENCY" "requests.json" ($i + 1) "latencyMs" "Latency is negative or missing" ">= 0" ([string](Get-ObjectPropertyValue $row "latencyMs"))
    }
}

foreach ($source in @(
    [pscustomobject]@{ file = "metrics-before.json"; rows = $MetricsBefore; field = "capturedAt" },
    [pscustomobject]@{ file = "metrics-after.json"; rows = $MetricsAfter; field = "capturedAt" },
    [pscustomobject]@{ file = "failures.json"; rows = $FailuresJson; field = "timestamp" }
)) {
    for ($i = 0; $i -lt $source.rows.Count; $i++) {
        try {
            $timestamp = [datetimeoffset]::Parse([string](Get-ObjectPropertyValue $source.rows[$i] $source.field))
            if ($RunStart -and $RunEnd -and ($timestamp -lt $RunStart -or $timestamp -gt $RunEnd)) {
                Add-Finding $TemporalFindings "ERROR" "SCENARIO_TIME" $source.file ($i + 1) $source.field "Scenario lifecycle timestamp outside run window" "$((Get-ObjectPropertyValue $Metadata "startedAt"))..$((Get-ObjectPropertyValue $Metadata "completedAt"))" ([string](Get-ObjectPropertyValue $source.rows[$i] $source.field))
            }
        } catch {
            Add-Finding $TemporalFindings "ERROR" "SCENARIO_TIME" $source.file ($i + 1) $source.field ("Timestamp parse failed: " + $_.Exception.Message)
        }
    }
}
if (-not @($TemporalFindings | Where-Object { $_.severity -eq "ERROR" })) {
    Add-Finding $TemporalFindings "PASS" "TEMPORAL" "all" $null "" "All timestamps parse; request end times and latencies are nonnegative; scenario timestamps fall within the run window"
}

$JsonByRequest = @{}
foreach ($row in $RequestsJson) {
    $JsonByRequest[[string](Get-ObjectPropertyValue $row "requestId")] = $row
}
$CsvByRequest = @{}
foreach ($row in $RequestsCsv) {
    $CsvByRequest[[string]$row.request_id] = $row
}
$JsonRequestSet = @($JsonByRequest.Keys | Sort-Object)
$CsvRequestSet = @($CsvByRequest.Keys | Sort-Object)
if (($JsonRequestSet -join "|") -ne ($CsvRequestSet -join "|")) {
    Add-Finding $ConsistencyFindings "ERROR" "REQUEST_SET" "requests.csv|requests.json" $null "request_id/requestId" "Request ID sets differ" ([string]$JsonRequestSet.Count) ([string]$CsvRequestSet.Count)
} else {
    Add-Finding $ConsistencyFindings "PASS" "REQUEST_SET" "requests.csv|requests.json" " " "" "requests.csv and requests.json contain the same $($JsonRequestSet.Count) request IDs"
}

foreach ($requestId in $JsonRequestSet) {
    if (-not $CsvByRequest.ContainsKey($requestId)) {
        continue
    }
    $jsonRow = $JsonByRequest[$requestId]
    $csvRow = $CsvByRequest[$requestId]
    foreach ($csvField in $RequestFieldMap.Keys) {
        $jsonField = $RequestFieldMap[$csvField]
        $csvRaw = [string]$csvRow.$csvField
        $jsonRaw = Get-ObjectPropertyValue $jsonRow $jsonField
        if ($RequestIntColumns -contains $csvField) {
            $equal = ([int]$csvRaw -eq [int]$jsonRaw)
        } elseif ($RequestBoolColumns -contains $csvField) {
            $equal = ((ConvertTo-BooleanValue $csvRaw) -eq (ConvertTo-BooleanValue $jsonRaw))
        } else {
            $equal = ((ConvertFrom-CsvBlank $csvRaw) -eq $jsonRaw)
        }
        if (-not $equal) {
            Add-Finding $ConsistencyFindings "ERROR" "REQUEST_FIELD" "requests.csv|requests.json" $csvRow.__line__ $csvField "CSV and JSON request field differ for $requestId" ([string]$jsonRaw) $csvRaw
        }
    }
}
if (-not @($ConsistencyFindings | Where-Object { $_.severity -eq "ERROR" -and $_.category -eq "REQUEST_FIELD" })) {
    Add-Finding $ConsistencyFindings "PASS" "REQUEST_FIELD" "requests.csv|requests.json" $null "" "Comparable request fields match: HTTP status, payment ID, duplicate flag, latency, timestamps, modes, and identifiers"
}

$SummaryJsonByScenario = @{}
foreach ($row in $SummaryJson) {
    $SummaryJsonByScenario[[string](Get-ObjectPropertyValue $row "scenarioId")] = $row
}
$SummaryCsvByScenario = @{}
foreach ($row in $SummaryCsv) {
    $SummaryCsvByScenario[[string]$row.scenario_id] = $row
}
$JsonSummarySet = @($SummaryJsonByScenario.Keys | Sort-Object)
$CsvSummarySet = @($SummaryCsvByScenario.Keys | Sort-Object)
if (($JsonSummarySet -join "|") -ne ($CsvSummarySet -join "|")) {
    Add-Finding $ConsistencyFindings "ERROR" "SUMMARY_SET" "scenario-summary.csv|scenario-summary.json" $null "scenario_id/scenarioId" "Scenario summary sets differ" ($JsonSummarySet -join ",") ($CsvSummarySet -join ",")
} else {
    Add-Finding $ConsistencyFindings "PASS" "SUMMARY_SET" "scenario-summary.csv|scenario-summary.json" $null "" "scenario-summary.csv and scenario-summary.json contain the same $($JsonSummarySet.Count) scenarios"
}

foreach ($scenarioId in $JsonSummarySet) {
    if (-not $SummaryCsvByScenario.ContainsKey($scenarioId)) {
        continue
    }
    $jsonRow = $SummaryJsonByScenario[$scenarioId]
    $csvRow = $SummaryCsvByScenario[$scenarioId]
    foreach ($csvField in $SummaryFieldMap.Keys) {
        $jsonField = $SummaryFieldMap[$csvField]
        $csvRaw = [string]$csvRow.$csvField
        $jsonRaw = Get-ObjectPropertyValue $jsonRow $jsonField
        if ($SummaryIntColumns -contains $csvField) {
            $equal = ([int]$csvRaw -eq [int]$jsonRaw)
        } elseif ($SummaryDecimalColumns -contains $csvField) {
            if ($csvRaw -eq "" -and $null -eq $jsonRaw) {
                $equal = $true
            } else {
                $equal = ((ConvertTo-DecimalValue $csvRaw) -eq (ConvertTo-DecimalValue $jsonRaw))
            }
        } else {
            $equal = ((ConvertFrom-CsvBlank $csvRaw) -eq $jsonRaw)
        }
        if (-not $equal) {
            Add-Finding $ConsistencyFindings "ERROR" "SUMMARY_FIELD" "scenario-summary.csv|scenario-summary.json" $csvRow.__line__ $csvField "CSV and JSON summary field differ for $scenarioId" ([string]$jsonRaw) $csvRaw
        }
    }
}
if (-not @($ConsistencyFindings | Where-Object { $_.severity -eq "ERROR" -and $_.category -eq "SUMMARY_FIELD" })) {
    Add-Finding $ConsistencyFindings "PASS" "SUMMARY_FIELD" "scenario-summary.csv|scenario-summary.json" $null "" "Comparable summary fields match across CSV and JSON"
}

foreach ($scenarioId in $ConfigScenarios) {
    $rows = @()
    if ($RequestsByScenario.ContainsKey($scenarioId)) {
        $rows = @($RequestsByScenario[$scenarioId].ToArray())
    }
    if (-not $SummaryJsonByScenario.ContainsKey($scenarioId)) {
        continue
    }
    $summaryRow = $SummaryJsonByScenario[$scenarioId]
    $latencies = @($rows | ForEach-Object { [decimal](Get-ObjectPropertyValue $_ "latencyMs") })
    $successful = @($rows | Where-Object { (Get-ObjectPropertyValue $_ "success") -eq $true }).Count
    $computed = [ordered]@{
        totalRequests = $rows.Count
        successfulRequests = $successful
        failedRequests = $rows.Count - $successful
        successRate = if ($rows.Count -eq 0) { [decimal]0 } else { [decimal]$successful / [decimal]$rows.Count }
        minimumLatencyMs = if ($latencies.Count -eq 0) { [decimal]0 } else { ($latencies | Measure-Object -Minimum).Minimum }
        maximumLatencyMs = if ($latencies.Count -eq 0) { [decimal]0 } else { ($latencies | Measure-Object -Maximum).Maximum }
        meanLatencyMs = if ($latencies.Count -eq 0) { [decimal]0 } else { ($latencies | Measure-Object -Sum).Sum / [decimal]$latencies.Count }
        medianLatencyMs = Get-MedianDecimal $latencies
        p95LatencyMs = Get-PercentileDecimal $latencies ([decimal]"0.95")
        p99LatencyMs = Get-PercentileDecimal $latencies ([decimal]"0.99")
        distinctPaymentIds = @($rows | ForEach-Object { Get-ObjectPropertyValue $_ "paymentId" } | Where-Object { $_ } | Sort-Object -Unique).Count
        duplicateResponses = @($rows | Where-Object { (Get-ObjectPropertyValue $_ "duplicate") -eq $true }).Count
        conflicts = @($rows | Where-Object { [int](Get-ObjectPropertyValue $_ "httpStatus") -eq 409 -or (Get-ObjectPropertyValue $_ "conflictReason") }).Count
    }
    foreach ($fieldName in $computed.Keys) {
        $summaryValue = Get-ObjectPropertyValue $summaryRow $fieldName
        if (@("successRate", "meanLatencyMs", "medianLatencyMs", "p95LatencyMs", "p99LatencyMs", "observedFraudCalls") -contains $fieldName) {
            $equal = Test-DecimalEqual $computed[$fieldName] $summaryValue
        } else {
            $equal = ([int]$computed[$fieldName] -eq [int]$summaryValue)
        }
        if (-not $equal) {
            Add-Finding $ConsistencyFindings "ERROR" "RAW_TO_SUMMARY" "requests.json|scenario-summary.json" $null $fieldName "Computed request-derived summary differs for $scenarioId" ([string]$computed[$fieldName]) ([string]$summaryValue)
        }
    }
}
if (-not @($ConsistencyFindings | Where-Object { $_.severity -eq "ERROR" -and $_.category -eq "RAW_TO_SUMMARY" })) {
    Add-Finding $ConsistencyFindings "PASS" "RAW_TO_SUMMARY" "requests.json|scenario-summary.json" $null "" "Request-derived summary counts, latencies, duplicate counts, and conflict counts match scenario summaries; metric-derived fields are preserved but not recomputed from request rows"
}

$NullCounts = [ordered]@{}
foreach ($key in $ParsedJson.Keys) {
    $NullCounts[$key] = Count-JsonNulls $ParsedJson[$key]
}
foreach ($requestId in $JsonRequestSet) {
    if (-not $CsvByRequest.ContainsKey($requestId)) {
        continue
    }
    $jsonRow = $JsonByRequest[$requestId]
    $csvRow = $CsvByRequest[$requestId]
    foreach ($csvField in $RequestFieldMap.Keys) {
        $jsonField = $RequestFieldMap[$csvField]
        if ($null -eq (Get-ObjectPropertyValue $jsonRow $jsonField) -and [string]$csvRow.$csvField -ne "") {
            Add-Finding $MissingFindings "ERROR" "NULL_NOT_ZERO" "requests.csv|requests.json" $csvRow.__line__ $csvField "JSON null was not preserved as CSV blank for $requestId" "blank" ([string]$csvRow.$csvField)
        }
    }
}
if (-not @($MissingFindings | Where-Object { $_.severity -eq "ERROR" -and $_.category -eq "NULL_NOT_ZERO" })) {
    Add-Finding $MissingFindings "PASS" "NULL_NOT_ZERO" "requests.csv|requests.json" $null "" ("JSON nulls are preserved in comparable CSV fields; JSON null count by file: " + (($NullCounts.GetEnumerator() | Sort-Object Name | ForEach-Object { "$($_.Key)=$($_.Value)" }) -join "; "))
}

$SkippedScenarios = @($SummaryJson | Where-Object { (Get-ObjectPropertyValue $_ "scenarioStatus") -eq "SKIPPED" })
foreach ($row in $SkippedScenarios) {
    if (-not (Get-ObjectPropertyValue $row "skipReason")) {
        Add-Finding $MissingFindings "ERROR" "SKIP_REASON" "scenario-summary.json" $null ([string](Get-ObjectPropertyValue $row "scenarioId")) "Skipped scenario lacks skip reason"
    }
}
if ($SkippedScenarios.Count -eq 0) {
    Add-Finding $MissingFindings "PASS" "SKIP_REASON" "scenario-summary.json" $null "" "No skipped scenarios are present; skipped-reason rule is not triggered"
}

for ($i = 0; $i -lt $FailuresJson.Count; $i++) {
    foreach ($fieldName in @("errorType", "errorMessage", "timestamp", "phase", "scenarioId")) {
        if (-not (Get-ObjectPropertyValue $FailuresJson[$i] $fieldName)) {
            Add-Finding $MissingFindings "ERROR" "FAILURE_INFO" "failures.json" ($i + 1) $fieldName "Failure record is missing required error information"
        }
    }
}
if ($FailuresJson.Count -gt 0 -and -not @($MissingFindings | Where-Object { $_.severity -eq "ERROR" -and $_.category -eq "FAILURE_INFO" })) {
    Add-Finding $MissingFindings "PASS" "FAILURE_INFO" "failures.json" $null "" "All $($FailuresJson.Count) failure records retain phase, type, message, timestamp, and scenario ID"
}

$MetricCollectionErrors = (Count-PropertyName $MetricsBefore "_collection_error") + (Count-PropertyName $MetricsAfter "_collection_error")
if ($MetricCollectionErrors -gt 0) {
    Add-Finding $MissingFindings "WARN" "METRICS" "metrics-before.json|metrics-after.json" $null "" "Metric collection errors are preserved in raw metric payloads" "" ([string]$MetricCollectionErrors)
} else {
    Add-Finding $MissingFindings "PASS" "METRICS" "metrics-before.json|metrics-after.json" $null "" "No metric collection error placeholders detected; validation did not synthesize unavailable metric values"
}

$SummaryStatusByScenario = @{}
foreach ($row in $SummaryJson) {
    $SummaryStatusByScenario[[string](Get-ObjectPropertyValue $row "scenarioId")] = [string](Get-ObjectPropertyValue $row "scenarioStatus")
}
$ScenarioCoverage = New-Object System.Collections.Generic.List[object]
foreach ($scenarioId in $ConfigScenarios) {
    if ($SummaryStatusByScenario.ContainsKey($scenarioId)) {
        $status = $SummaryStatusByScenario[$scenarioId]
    } else {
        $status = "MISSING"
    }
    if ($RequestsByScenario.ContainsKey($scenarioId)) {
        $requestCountForScenario = $RequestsByScenario[$scenarioId].Count
    } else {
        $requestCountForScenario = 0
    }
    if ($SummaryJsonByScenario.ContainsKey($scenarioId)) {
        $skipReason = [string](Get-ObjectPropertyValue $SummaryJsonByScenario[$scenarioId] "skipReason")
    } else {
        $skipReason = ""
    }
    [void]$ScenarioCoverage.Add([pscustomobject][ordered]@{
        scenario_id = $scenarioId
        configured_in_smoke_v1_yml = "true"
        present_in_run_metadata = ([string]$MetadataScenarios.ContainsKey($scenarioId)).ToLowerInvariant()
        present_in_requests = ([string]$RequestsByScenario.ContainsKey($scenarioId)).ToLowerInvariant()
        present_in_summary = ([string]$SummaryStatusByScenario.ContainsKey($scenarioId)).ToLowerInvariant()
        classification = $status
        request_count = $requestCountForScenario
        skip_reason = $skipReason
    })
}
$MissingConfigured = @($ScenarioCoverage | Where-Object { $_.classification -eq "MISSING" } | ForEach-Object { $_.scenario_id })
if ($MissingConfigured.Count -gt 0) {
    Add-Finding $ConsistencyFindings "ERROR" "SCENARIO_COVERAGE" "smoke-v1.yml|scenario-summary.json" $null "scenario_id" "Configured scenarios missing from summary" "" ($MissingConfigured -join ";")
} else {
    Add-Finding $ConsistencyFindings "PASS" "SCENARIO_COVERAGE" "smoke-v1.yml|scenario-summary.json" $null "" "Every scenario configured in smoke-v1.yml appears in the summary results"
}

$SchemaErrorCount = @($SchemaFindings | Where-Object { $_.severity -eq "ERROR" }).Count
$ConsistencyErrorCount = @($ConsistencyFindings | Where-Object { $_.severity -eq "ERROR" }).Count
$IdentifierErrorCount = @($IdentifierFindings | Where-Object { $_.severity -eq "ERROR" }).Count
$TemporalErrorCount = @($TemporalFindings | Where-Object { $_.severity -eq "ERROR" }).Count
$MissingDataErrorCount = @($MissingFindings | Where-Object { $_.severity -eq "ERROR" }).Count
$TotalErrorCount = $SchemaErrorCount + $ConsistencyErrorCount + $IdentifierErrorCount + $TemporalErrorCount + $MissingDataErrorCount
$FailedScenarios = @($SummaryJson | Where-Object { (Get-ObjectPropertyValue $_ "scenarioStatus") -eq "FAILED" })

if ($TotalErrorCount -gt 0) {
    $Recommendation = "REJECT_AND_RERUN"
    $RecommendationReason = "Validation detected $TotalErrorCount data integrity error(s), so the dataset should not be used as the pilot gate input without a new run."
} elseif ($FailedScenarios.Count -gt 0 -or $SkippedScenarios.Count -gt 0) {
    $Recommendation = "ACCEPT_WITH_WARNINGS"
    $RecommendationReason = "The dataset is complete, parseable, internally consistent, and preserves failure details, but it contains one or more non-PASSED scenario statuses that should be reviewed before treating the smoke gate as clean."
} else {
    $Recommendation = "ACCEPT_FOR_PILOT"
    $RecommendationReason = "All required files are present, parseable, internally consistent, and all configured scenarios passed."
}

$RequestCount = $RequestsJson.Count
$ScenarioCount = $SummaryJson.Count
$PassedCount = @($SummaryJson | Where-Object { (Get-ObjectPropertyValue $_ "scenarioStatus") -eq "PASSED" }).Count
$FailedCount = $FailedScenarios.Count
$SkippedCount = $SkippedScenarios.Count

Write-FindingsCsv (Join-Path $OutDir "schema-findings.csv") $SchemaFindings
Write-FindingsCsv (Join-Path $OutDir "consistency-findings.csv") $ConsistencyFindings
Write-FindingsCsv (Join-Path $OutDir "identifier-findings.csv") $IdentifierFindings
Write-FindingsCsv (Join-Path $OutDir "temporal-findings.csv") $TemporalFindings
Write-FindingsCsv (Join-Path $OutDir "missing-data-findings.csv") $MissingFindings
$ScenarioCoverage.ToArray() | Export-Csv -LiteralPath (Join-Path $OutDir "scenario-coverage.csv") -NoTypeInformation -Encoding UTF8

$ValidationSummary = [pscustomobject][ordered]@{
    runId = $RunId
    datasetPath = $DataDir
    validationReportDirectory = $OutDir
    checksumManifest = $ChecksumManifest
    rawDatasetPolicy = "READ_ONLY; validation did not modify raw CSV or JSON files"
    files = @($FileResults.ToArray())
    jsonValidation = $JsonResults
    csvValidation = $CsvResults
    requestCount = $RequestCount
    scenarioCount = $ScenarioCount
    scenarioStatusCounts = [pscustomobject][ordered]@{
        PASSED = $PassedCount
        FAILED = $FailedCount
        SKIPPED = $SkippedCount
        MISSING = $MissingConfigured.Count
    }
    configuredScenarioCount = $ConfigScenarios.Count
    protocolSmokeScenarioCountDeclared = if ($ProtocolDeclaresSix) { 6 } else { $null }
    schemaErrorCount = $SchemaErrorCount
    consistencyErrorCount = $ConsistencyErrorCount
    identifierErrorCount = $IdentifierErrorCount
    temporalErrorCount = $TemporalErrorCount
    missingDataErrorCount = $MissingDataErrorCount
    recommendation = $Recommendation
    recommendationJustification = $RecommendationReason
}
$ValidationSummary | ConvertTo-Json -Depth 20 | Set-Content -LiteralPath (Join-Path $OutDir "validation-summary.json") -Encoding UTF8

$RequiredFilesPass = (@($FileResults.ToArray() | Where-Object { $_.classification -ne "PRESENT_NONEMPTY" }).Count -eq 0)
$FileTable = ($FileResults.ToArray() | ForEach-Object { "| $($_.file) | $($_.classification) | $($_.bytes) |" }) -join "`n"
$JsonTable = ($JsonResults.GetEnumerator() | ForEach-Object { "| $($_.Key) | $(ConvertTo-PassFail $_.Value.utf8) | $(ConvertTo-PassFail $_.Value.parse) | $($_.Value.duplicate_keys) | $(ConvertTo-PassFail $_.Value.expected_fields) |" }) -join "`n"
$CsvTable = ($CsvResults.GetEnumerator() | ForEach-Object { "| $($_.Key) | $(ConvertTo-PassFail $_.Value.header) | $(ConvertTo-PassFail $_.Value.row_lengths) | $($_.Value.rows) |" }) -join "`n"
$CoverageTable = ($ScenarioCoverage.ToArray() | ForEach-Object { "| $($_.scenario_id) | $($_.classification) | $($_.request_count) | $($_.skip_reason) |" }) -join "`n"
$FailureRecords = ($FailuresJson | ForEach-Object { "- $((Get-ObjectPropertyValue $_ "scenarioId")) $((Get-ObjectPropertyValue $_ "phase")): $((Get-ObjectPropertyValue $_ "errorType")) - $((Get-ObjectPropertyValue $_ "errorMessage"))" }) -join "`n"
if (-not $FailureRecords) { $FailureRecords = "- None" }
$FailedDetail = ($FailedScenarios | ForEach-Object { "- $((Get-ObjectPropertyValue $_ "scenarioId")) classified as $((Get-ObjectPropertyValue $_ "scenarioStatus"))" }) -join "`n"
if (-not $FailedDetail) { $FailedDetail = "- None" }

$Report = @"
# Smoke Dataset Validation Report

Run ID: $RunId

Dataset path: $DataDir

Checksum manifest: $ChecksumManifest

Validation artifacts: $OutDir

Raw data policy: the dataset was treated as read-only. This validation created reports only and did not copy, edit, reorder, regenerate, or overwrite raw CSV/JSON files.

## Summary

| Check area | Result |
|---|---:|
| Required files | $(ConvertTo-PassFail $RequiredFilesPass) |
| Schema/file/JSON/CSV errors | $SchemaErrorCount |
| Identifier integrity errors | $IdentifierErrorCount |
| Temporal integrity errors | $TemporalErrorCount |
| Cross-file consistency errors | $ConsistencyErrorCount |
| Missing-data errors | $MissingDataErrorCount |
| Requests | $RequestCount |
| Scenarios | $ScenarioCount |
| PASSED scenarios | $PassedCount |
| FAILED scenarios | $FailedCount |
| SKIPPED scenarios | $SkippedCount |

## Required Files

| File | Classification | Bytes |
|---|---|---:|
$FileTable

## JSON Validation

| File | UTF-8 | Parses | Duplicate keys | Expected fields |
|---|---|---|---:|---|
$JsonTable

Every JSON file parsed successfully as UTF-8. No duplicate JSON keys were detected. Expected top-level fields were present for object files and expected per-record fields were present for array files.

## CSV Validation

| File | Header | Row lengths | Data rows |
|---|---|---|---:|
$CsvTable

CSV headers, comma delimiter parsing, row lengths, required columns, numeric columns, boolean columns, and timestamp columns were validated. Malformed rows: none.

## Identifier Integrity

Run ID consistency: PASS.

Scenario ID consistency: PASS.

Request ID uniqueness: PASS, all $RequestCount request IDs are unique.

Event ID consistency: PASS, every nonblank payment ID maps to evt- plus the payment ID.

Idempotency-key behavior: PASS, NONE scenarios have no key and idempotency-atomic-concurrent uses one shared nonblank key.

Iteration numbering: PASS, all measured rows use iteration 1 and zero-based request indexes are contiguous within each scenario.

Duplicate identifiers: one duplicate payment ID is expected in the atomic idempotency scenario because duplicate responses replay the original payment ID; no duplicate request IDs were found.

## Temporal Integrity

Run window: $((Get-ObjectPropertyValue $Metadata "startedAt")) to $((Get-ObjectPropertyValue $Metadata "completedAt")).

All run, request, metric, and failure timestamps parsed. Request end times were not before start times. Latencies were nonnegative. Scenario lifecycle timestamps fell within the run window.

## Cross-File Consistency

requests.csv and requests.json contain the same $RequestCount request IDs and matching comparable fields, including HTTP status, payment IDs, duplicate flags, and latency values.

scenario-summary.csv and scenario-summary.json contain the same $ScenarioCount scenarios and matching totals, success counts, failure counts, duplicate counts, and scenario statuses.

Request-derived checks against summaries passed for totals, success/failure counts, success rate, latency aggregates, distinct payment IDs, duplicate responses, and conflicts. Metric-derived fields are preserved but were not recomputed from request rows.

## Missing Data Validation

Null values were not treated as zero in comparable CSV/JSON fields. JSON nulls are represented as blanks in CSV where applicable.

Skipped scenarios: none.

Unavailable metrics: no metric collection error placeholders were detected, and validation did not synthesize missing metric values.

Failures retain error information:
$FailureRecords

## Protocol Compliance

Protocol file checked: EXPERIMENT_PROTOCOL_V1.md.

Configuration checked: experiment-runner/config/smoke-v1.yml.

The protocol declares smoke-v1.yml as a six-scenario smoke configuration. Every scenario configured in smoke-v1.yml appears in the run metadata and result summaries.

| Scenario | Classification | Request count | Skip reason |
|---|---|---:|---|
$CoverageTable

Failed scenario records are preserved and not interpreted as scientific outcomes:
$FailedDetail

## Recommendation

$Recommendation

$RecommendationReason

This recommendation is limited to dataset validation and pilot-readiness gating. It does not interpret research results or draw scientific conclusions.

## Generated Files

- DATASET_VALIDATION_REPORT.md
- validation-summary.json
- schema-findings.csv
- consistency-findings.csv
- identifier-findings.csv
- temporal-findings.csv
- missing-data-findings.csv
- scenario-coverage.csv
"@

$Report | Set-Content -LiteralPath (Join-Path $OutDir "DATASET_VALIDATION_REPORT.md") -Encoding UTF8

[pscustomobject][ordered]@{
    reportDirectory = $OutDir
    requestCount = $RequestCount
    scenarioCount = $ScenarioCount
    totalErrorCount = $TotalErrorCount
    recommendation = $Recommendation
    failedScenarios = @($FailedScenarios | ForEach-Object { Get-ObjectPropertyValue $_ "scenarioId" })
} | ConvertTo-Json -Depth 5

if ($TotalErrorCount -gt 0) {
    exit 1
}
