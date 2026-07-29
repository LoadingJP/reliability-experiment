# Usage

## Windows

```powershell
.\analysis\run-analysis.ps1
```

Run without tests after tests have already passed:

```powershell
.\analysis\run-analysis.ps1 -SkipTests
```

Analyze a different dataset:

```powershell
.\analysis\run-analysis.ps1 -DatasetPath "C:\path\to\runner-output"
```

## Unix-Like Systems

```bash
./analysis/run-analysis.sh /path/to/runner-output
```

## Direct CLI

```bash
mvn -q -f analysis/pom.xml test
mvn -q -f analysis/pom.xml -DskipTests package
java -jar analysis/target/analysis-pipeline.jar \
  --dataset /path/to/runner-output \
  --output analysis \
  --config analysis/config/analysis-config.json
```

## Exit Behavior

The command exits nonzero on malformed data or failed schema validation. Missing
optional fields are written to `reports/validation-report.md` and do not fail the
run.
