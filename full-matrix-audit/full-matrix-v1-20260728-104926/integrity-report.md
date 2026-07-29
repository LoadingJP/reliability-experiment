# Integrity Report

Run ID: full-matrix-v1-20260728-104926
Validation verdict: PASS
Generated at UTC: 2026-07-29T15:46:11.1397508+00:00

## File Inventory
| file | bytes | last_write_time_utc |
| --- | --- | --- |
| environment.json | 485 | 2026-07-28T16:06:07.5159681Z |
| failures.json | 1138 | 2026-07-28T16:29:23.9072051Z |
| metrics-after.json | 10318291 | 2026-07-28T16:29:23.8945220Z |
| metrics-before.json | 10316120 | 2026-07-28T16:29:23.4932420Z |
| requests.csv | 5002174 | 2026-07-28T16:29:23.1549474Z |
| requests.json | 23114048 | 2026-07-28T16:29:22.9428139Z |
| run-metadata.json | 28818 | 2026-07-28T16:29:21.9550346Z |
| scenario-summary.csv | 6874 | 2026-07-28T16:29:23.9024274Z |
| scenario-summary.json | 28900 | 2026-07-28T16:29:23.8989443Z |

## Aggregate Counts
| item | value |
| --- | --- |
| Configured scenarios | 42 |
| Configured iterations | 5 |
| PASSED scenarios | 39 |
| FAILED scenarios | 0 |
| SKIPPED scenarios | 3 |
| requests.csv rows | 13580 |
| requests.json rows | 13580 |
| scenario-summary.csv rows | 42 |
| scenario-summary.json rows | 42 |
| metrics-before snapshots | 39 |
| metrics-after snapshots | 39 |
| failures.json records | 3 |
| failed request rows | 6931 |

## Check Results
| check_id | category | severity | status | file | message | details |
| --- | --- | --- | --- | --- | --- | --- |
| INV-001 | file inventory | ERROR | PASS | C:\Users\13462\EB2 NIW MICROSERVICES\research-data\full-matrix-v1\full-matrix-v1-20260728-104926 | All required primary dataset files exist. | required=9 |
| INV-002 | file inventory | WARNING | PASS | C:\Users\13462\EB2 NIW MICROSERVICES\research-data\full-matrix-v1\full-matrix-v1-20260728-104926 | Primary dataset inventory contains only expected files. | files=9 |
| CHK-001 | checksum verification | ERROR | PASS | C:\Users\13462\EB2 NIW MICROSERVICES\research-data\full-matrix-v1\full-matrix-v1-20260728-104926.sha256 | Checksum manifest exists. |  |
| CHK-002 | checksum verification | ERROR | PASS | full-matrix-v1-20260728-104926.sha256 | Checksum manifest syntax is valid. | entries=9 |
| CHK-003 | checksum verification | ERROR | PASS | full-matrix-v1-20260728-104926.sha256 | All manifest hashes match the dataset files. | checked=9 |
| CHK-004 | checksum verification | ERROR | PASS | full-matrix-v1-20260728-104926.sha256 | Manifest inventory matches required dataset files. | entries=9 |
| JSON-run-metadata.json | JSON validity | ERROR | PASS | run-metadata.json | JSON parses successfully. |  |
| JSON-environment.json | JSON validity | ERROR | PASS | environment.json | JSON parses successfully. |  |
| JSON-requests.json | JSON validity | ERROR | PASS | requests.json | JSON parses successfully. |  |
| JSON-metrics-before.json | JSON validity | ERROR | PASS | metrics-before.json | JSON parses successfully. |  |
| JSON-metrics-after.json | JSON validity | ERROR | PASS | metrics-after.json | JSON parses successfully. |  |
| JSON-scenario-summary.json | JSON validity | ERROR | PASS | scenario-summary.json | JSON parses successfully. |  |
| JSON-failures.json | JSON validity | ERROR | PASS | failures.json | JSON parses successfully. |  |
| CSV-001 | CSV integrity | ERROR | PASS | requests.csv | requests.csv header and row field counts are valid. | rows=13580 |
| CSV-002 | CSV integrity | ERROR | PASS | scenario-summary.csv | scenario-summary.csv header and row field counts are valid. | rows=42 |
| META-001 | metadata consistency | ERROR | PASS | run-metadata.json | Run ID matches requested run ID. | runId=full-matrix-v1-20260728-104926 |
| META-002 | metadata consistency | ERROR | PASS | run-metadata.json | Configured scenario count is 42. |  |
| META-003 | metadata consistency | ERROR | PASS | run-metadata.json | Configured iteration count is 5. |  |
| ID-001 | unique identifiers | ERROR | PASS | run-metadata.json | Configured scenario IDs are unique. | unique=42 |
| META-004 | metadata consistency | ERROR | PASS | experiment-runner/config/full-matrix-v1.yml | Configuration file scenario IDs match run metadata. | scenarios=42 |
| ENV-001 | environment files | ERROR | PASS | environment.json | Environment snapshot contains required top-level fields. |  |
| ENV-002 | environment files | WARNING | PASS | C:\Users\13462\EB2 NIW MICROSERVICES\reliability-full-matrix-validation\full-matrix-audit\full-matrix-v1-20260728-104926 | Audit environment/support files exist. | files=environment-summary.md;docker-compose-ps-before.txt;docker-compose-ps-after.txt;build-result.txt;git-state.txt;experiment-command.txt |
| REQ-001 | request verification | ERROR | PASS | requests.* | Request row counts match expected count. | csv=13580; json=13580; expected=13580 |
| SUM-001 | summary counts | ERROR | PASS | scenario-summary.* | Scenario summary row counts match configured scenario count. | csv=42; json=42; expected=42 |
| REQ-002 | CSV/JSON consistency | ERROR | PASS | requests.* | requests.csv rows match requests.json for exported fields. | rows=13580 |
| SUM-002 | CSV/JSON consistency | ERROR | PASS | scenario-summary.* | scenario-summary.csv rows match scenario-summary.json fields. | rows=42 |
| ORPH-001 | orphan records | ERROR | PASS | dataset | No records reference unconfigured scenario IDs. |  |
| ID-002 | duplicated request IDs | ERROR | PASS | requests.json | Request IDs are present and unique. | unique=13580; rows=13580 |
| ID-003 | unique identifiers | ERROR | PASS | requests.json | Request ID format matches run/scenario/iteration/request index. |  |
| ID-004 | unique identifiers | ERROR | PASS | requests.json | Event IDs are derivable from payment IDs where payment IDs exist. |  |
| SCN-001 | scenario verification | ERROR | PASS | scenario-summary.json | Scenario status counts match expected values. | PASSED=39; FAILED=0; SKIPPED=3 |
| SCN-002 | duplicated scenario IDs | ERROR | PASS | scenario-summary.json | Each configured scenario appears exactly once in summary. | scenarios=42 |
| REQ-003 | request counts | ERROR | PASS | requests.json | Configured request counts match observed rows for all scenarios. | expectedRows=13580; observed=13580 |
| ITER-001 | missing iterations | ERROR | PASS | requests.json | All non-skipped scenarios contain iterations 1 through 5. |  |
| FAIL-001 | failed request accounting | ERROR | PASS | requests.json;scenario-summary.json | Failed request rows are accounted for in summaries and retain error context. | failedRows=6931; summaryFailed=6931 |
| SKIP-001 | skipped scenario accounting | ERROR | PASS | scenario-summary.json;failures.json | Skipped scenarios have reasons, zero requests, and matching failure records. | skipped=3 |
| MET-001 | metrics consistency | ERROR | PASS | metrics-before.json;metrics-after.json | Metric snapshots cover all passed scenarios once with expected phases. | before=39; after=39 |
| TIME-001 | timestamp verification | ERROR | PASS | dataset | Run, environment, request, and metric timestamps are chronological. | startedAt=2026-07-28T16:06:07.464930200Z; completedAt=2026-07-28T16:29:21.131368100Z |
| LAT-001 | request verification | ERROR | PASS | requests.json | All latency values are non-negative. |  |
| RAW-001 | raw-summary verification | ERROR | PASS | requests.json;metrics-before.json;metrics-after.json;failures.json;scenario-summary.json | Every scenario summary value is derivable from raw requests, metrics, and failure/skip records. | summaries=42 |
| NAN-001 | null and NaN handling | ERROR | PASS | dataset | Quoted textual NaN appears only in raw metric snapshots and is absent from derived outputs. | metrics-before=984; metrics-after=1008; derived=0 |
| NAN-002 | null and NaN handling | ERROR | PASS | scenario-summary.* | Optional summary metrics use null in JSON and blank CSV fields only for skipped scenarios. |  |
| PLACE-001 | placeholder scan | ERROR | PASS | dataset | No placeholder-like values remain in JSON string values or CSV cells. | patterns=TODO,TBD,FIXME,PLACEHOLDER,REPLACE_ME,CHANGEME,FABRICATED,DUMMY |
| META-005 | metadata consistency | ERROR | PASS | dataset | Run ID is consistent across all run-scoped records. | runId=full-matrix-v1-20260728-104926 |
