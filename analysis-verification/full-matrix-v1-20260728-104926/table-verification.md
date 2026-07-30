# Table Verification

Every generated CSV table was rebuilt independently from the validated dataset using PowerShell data structures, not the Java analysis pipeline implementation.

| table | expected rows | actual rows | numerical cells checked | mismatches | status |
| --- | ---: | ---: | ---: | ---: | --- |
| scenario_summary | 42 | 42 | 336 | 0 | PASS |
| latency_summary | 42 | 42 | 378 | 0 | PASS |
| retry_summary | 42 | 42 | 294 | 0 | PASS |
| failure_summary | 42 | 42 | 210 | 0 | PASS |
| idempotency_summary | 42 | 42 | 210 | 0 | PASS |
| kafka_delivery_summary | 42 | 42 | 168 | 0 | PASS |
| request_distribution | 48 | 48 | 96 | 0 | PASS |
| iteration_summary | 195 | 195 | 1365 | 0 | PASS |

Tolerance policy: integer and categorical cells require exact text equality. Decimal cells require exact equality after independently applying the documented 3-decimal half-up output formatting; this corresponds to a display tolerance of at most 0.0005 before formatting.
