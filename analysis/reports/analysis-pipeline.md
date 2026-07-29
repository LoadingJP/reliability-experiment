# Analysis Pipeline

The pipeline has three stages:

## Validate

The validator requires the V1 runner files listed in
`config/analysis-config.json`. Missing files, malformed CSV rows, invalid JSON,
missing required columns, missing required JSON fields, invalid numeric values,
invalid booleans, invalid timestamps, duplicate CSV headers, and cross-file run
ID mismatches fail the run.

Optional fields are not filled with synthetic values. Missing optional fields
are reported as warnings and downstream tables leave unavailable values blank.

## Derive

Derived tables are computed from raw request observations, JSON request extras,
scenario summaries, failure records, and scenario configuration metadata. Null
and blank values remain distinct from measured zero values.

## Render

Tables are written as both CSV and Markdown. Figures are written as SVG so they
are publication-friendly, diffable, and deterministic without a plotting runtime.
