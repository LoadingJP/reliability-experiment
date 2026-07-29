param(
    [string]$DatasetPath = "",
    [string]$OutputRoot = "",
    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"

$AnalysisRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$RepositoryRoot = Split-Path -Parent $AnalysisRoot

if ([string]::IsNullOrWhiteSpace($DatasetPath)) {
    $DatasetPath = Join-Path $RepositoryRoot "..\research-data\full-matrix-v1\full-matrix-v1-20260728-104926"
}
if ([string]::IsNullOrWhiteSpace($OutputRoot)) {
    $OutputRoot = $AnalysisRoot
}

$DatasetPath = [System.IO.Path]::GetFullPath($DatasetPath)
$OutputRoot = [System.IO.Path]::GetFullPath($OutputRoot)
$ConfigPath = Join-Path $AnalysisRoot "config\analysis-config.json"
$JarPath = Join-Path $AnalysisRoot "target\analysis-pipeline.jar"

if (-not (Test-Path -LiteralPath $DatasetPath -PathType Container)) {
    throw "Dataset path does not exist: $DatasetPath"
}

$MavenCommand = Get-Command mvn.cmd -ErrorAction SilentlyContinue
if ($null -eq $MavenCommand) {
    $MavenCommand = Get-Command mvn -ErrorAction SilentlyContinue
}
if ($null -eq $MavenCommand) {
    throw "Maven is required to build the analysis pipeline."
}

if (-not $SkipTests) {
    & $MavenCommand.Source -q -f (Join-Path $AnalysisRoot "pom.xml") test
}

& $MavenCommand.Source -q -f (Join-Path $AnalysisRoot "pom.xml") -DskipTests package
& java -jar $JarPath --dataset $DatasetPath --output $OutputRoot --config $ConfigPath
