# Pilot Execution Report

Run ID: pilot-v1-20260728-093751
Current commit: 3cd2a9ac40a40612e78bab944f0d959b6910392b
Branch: feature/pilot-execution
Agent 1 source fix: 961224dac05bb666b7ef55df9a2102de02c38b1b
Agent 1 recommendation: PROCEED_TO_PILOT_WITH_DOCUMENTED_LIMITATION
Build command: mvn clean verify
Build result: PASS
Runtime verification result: PASS on warmed runtime after preserved transient failures
Runner command: java -jar experiment-runner/target/experiment-runner.jar --config experiment-runner/config/pilot-v1.yml --run-id pilot-v1-20260728-093751 --output-dir results
Raw result path: C:\Users\13462\EB2 NIW MICROSERVICES\reliability-pilot\results\pilot-v1-20260728-093751
External copied dataset path: C:\Users\13462\EB2 NIW MICROSERVICES\research-data\pilot-v1\pilot-v1-20260728-093751
Checksum manifest path: C:\Users\13462\EB2 NIW MICROSERVICES\research-data\pilot-v1\pilot-v1-20260728-093751.sha256
External Docker log path: C:\Users\13462\EB2 NIW MICROSERVICES\research-data\pilot-v1\pilot-v1-20260728-093751-audit\docker-compose-logs.txt

Configured scenario count: 14
Configured iterations: 3
Default request count: 30
Default concurrency: 5
Scenario status counts:
PASSED: 13
SKIPPED: 1
Request-row count: 912

Expected raw files generated:
run-metadata.json
environment.json
requests.csv
requests.json
metrics-before.json
metrics-after.json
scenario-summary.csv
scenario-summary.json
failures.json

Integrity check result: FAIL: no NaN-as-text in raw files. See integrity-checks.txt.

Protocol or implementation defects discovered during pilot execution: raw Actuator metric snapshots include textual NaN values: metrics-before.json has 328, metrics-after.json has 352. Raw files were preserved unchanged.

No scientific conclusions are made in this audit report.
