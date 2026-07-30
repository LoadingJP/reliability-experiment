# Analysis Output Verification Report

Run ID: full-matrix-v1-20260728-104926

Dataset: C:\Users\13462\EB2 NIW MICROSERVICES\research-data\full-matrix-v1\full-matrix-v1-20260728-104926

Final verdict: PASS

## Scope

This verification independently checked that the analysis pipeline transforms the validated full-matrix V1 dataset into generated tables, figures, and reports without modifying raw data. It does not write the research paper and does not make scientific conclusions.

## Baseline

- Repository branch: feature/analysis-verification
- Starting commit: 4f73eec
- Working tree before work: clean
- Java: OpenJDK 21.0.1
- Maven: Apache Maven 3.9.16
- Primary dataset: external to repository

## Raw Dataset Integrity

Fresh SHA-256 hashes were calculated before and after analysis for all nine raw files. The before/after manifests match exactly and match the validated external manifest.

| file | bytes | last_write_time_utc |
| --- | ---: | --- |
| run-metadata.json | 28818 | 2026-07-28T16:29:21.9550346Z |
| environment.json | 485 | 2026-07-28T16:06:07.5159681Z |
| requests.csv | 5002174 | 2026-07-28T16:29:23.1549474Z |
| requests.json | 23114048 | 2026-07-28T16:29:22.9428139Z |
| metrics-before.json | 10316120 | 2026-07-28T16:29:23.4932420Z |
| metrics-after.json | 10318291 | 2026-07-28T16:29:23.8945220Z |
| scenario-summary.csv | 6874 | 2026-07-28T16:29:23.9024274Z |
| scenario-summary.json | 28900 | 2026-07-28T16:29:23.8989443Z |
| failures.json | 1138 | 2026-07-28T16:29:23.9072051Z |

## Test And Generation Results

- Required test command: mvn -q -f analysis\pom.xml test
- Test result: 7 tests, 7 passed, 0 failures, 0 errors, 0 skipped, exit code 0
- Exact analysis command: .\analysis\run-analysis.ps1 -DatasetPath "C:\Users\13462\EB2 NIW MICROSERVICES\research-data\full-matrix-v1\full-matrix-v1-20260728-104926" -OutputRoot "C:\Users\13462\EB2 NIW MICROSERVICES\analysis-output-verification-work\full-matrix-v1-20260728-104926\run-1-20260730-verify"
- Generated outputs: 8 logical tables / 16 table files, 8 figures, 4 reports
- Pipeline warnings: 0
- Pipeline errors: 0

## Numerical Reconciliation

- Numerical cells checked: 3057
- Numerical mismatches: 0
- Table mismatches: 0
- Percentile algorithm verified: linear interpolation at (n - 1) * p
- Throughput formula verified: request_count / (max(end_time) - min(start_time))

## Figure Verification

- Figure files checked: 8
- Figure mismatches: 0
- SVG/XML parse: PASS
- Titles, axis labels, units, and applicable legend checks: PASS
- Source categories and plotted values: PASS
- Skipped scenarios excluded from measurement figures: PASS

## Missing Values

- Generated textual NaN occurrences: 0
- Raw textual NaN occurrences: metrics-before=984; metrics-after=1008
- Optional skipped-scenario metric blanks preserved: PASS
- No missing optional value was accepted as a plotted zero.

## Cross-Format And Determinism

- CSV/Markdown table consistency: PASS
- Report run ID and dataset references: PASS
- Determinism: byte-for-byte deterministic match across 28 generated files

## Defects

No genuine analysis-pipeline defect was discovered during this verification, and no pipeline fix was made.

## Suitability

The verified generated outputs are suitable as reproducible pipeline outputs for downstream statistical interpretation. This statement is limited to transformation correctness and does not provide scientific interpretation.
