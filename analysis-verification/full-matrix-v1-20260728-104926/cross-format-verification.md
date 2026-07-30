# Cross-Format Verification

CSV and Markdown representations of each generated table were parsed and compared cell-for-cell.

| artifact | csv rows | markdown rows | mismatches | status |
| --- | ---: | ---: | ---: | --- |
| scenario_summary | 42 | 42 | 0 | PASS |
| latency_summary | 42 | 42 | 0 | PASS |
| retry_summary | 42 | 42 | 0 | PASS |
| failure_summary | 42 | 42 | 0 | PASS |
| idempotency_summary | 42 | 42 | 0 | PASS |
| kafka_delivery_summary | 42 | 42 | 0 | PASS |
| request_distribution | 48 | 48 | 0 | PASS |
| iteration_summary | 195 | 195 | 0 | PASS |

Generated reports were checked for the run ID full-matrix-v1-20260728-104926 and dataset directory full-matrix-v1-20260728-104926.
