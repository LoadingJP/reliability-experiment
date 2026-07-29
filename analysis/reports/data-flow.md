# Data Flow

1. The runner output directory is supplied with `--dataset`.
2. Required files are checked before any output is written.
3. CSV files are parsed with a strict RFC-style parser.
4. JSON files are parsed with Jackson and validated against configured required
   fields.
5. Request rows are enriched with optional request JSON fields when present.
6. Scenario metadata is read from `run-metadata.json`.
7. Tables are derived from request observations, scenario summaries, failures,
   and scenario metadata.
8. Figures are generated as deterministic SVG files from the same in-memory
   derived data.
9. Reports and input manifests are written last.

No raw dataset file is modified during the flow.
