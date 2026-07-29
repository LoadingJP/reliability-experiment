# Reliability Experiment Analysis Pipeline

This directory contains the reproducible analysis pipeline for the completed
Version 1 reliability experiment. It converts validated raw runner outputs into
publication-ready tables, SVG figures, and validation reports.

The pipeline never edits raw datasets. It reads the dataset directory supplied
at run time, validates required CSV columns and JSON fields, warns about missing
optional metadata, and rewrites only generated files under `analysis/tables`,
`analysis/figures`, and selected generated reports.

## Quick Start

From the repository root on Windows:

```powershell
.\analysis\run-analysis.ps1
```

To analyze another compatible dataset:

```powershell
.\analysis\run-analysis.ps1 -DatasetPath "C:\path\to\dataset"
```

On Unix-like systems with Java 21 and Maven:

```bash
./analysis/run-analysis.sh /path/to/dataset
```

The default dataset path points to the completed V1 run supplied with this task:

`..\research-data\full-matrix-v1\full-matrix-v1-20260728-104926`

## Outputs

- `tables/*.csv` and `tables/*.md`: deterministic publication tables.
- `figures/*.svg`: deterministic vector figures.
- `reports/analysis-summary.md`: run-level generated output inventory.
- `reports/validation-report.md`: schema checks, row counts, and warnings.
- `reports/input-manifest.json`: input file sizes and SHA-256 checksums.

See `reports/usage.md` and `reports/output-reference.md` for details.
