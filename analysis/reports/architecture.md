# Architecture

The analysis pipeline is a small Java 21 command-line application. It is kept
inside `analysis/` and is not added to the parent Maven reactor, so the research
services remain unchanged.

## Components

- `run-analysis.ps1` and `run-analysis.sh` build, test, and run the CLI.
- `config/analysis-config.json` declares required files, CSV columns, JSON
  fields, optional fields, and figure settings.
- `scripts/src/main/java` contains the deterministic reader, validator, table
  generator, figure generator, and report writer.
- `scripts/src/test/java` contains automated tests for parsers, schema
  validation, and deterministic output.

## Determinism

All derived outputs are sorted by stable keys, numeric formatting uses
`Locale.US`, generated reports omit wall-clock timestamps, and existing generated
tables and figures are overwritten on each run.

## Data Safety

Raw files are opened read-only. The pipeline writes only to the configured
analysis output root.
