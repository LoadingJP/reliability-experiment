# Figure Verification

Each SVG was parsed as XML. Titles, axis labels, units, legends where applicable, source categories, and source-data values were checked against independently recomputed data.

| figure | status | details |
| --- | --- | --- |
| failure_distribution | PASS | categories=4; missing_categories=0; missing_values=0 |
| iteration_comparison | PASS | iterations=5; mean_points=5; p95_points=5; legend_present=True |
| latency_boxplot | PASS | boxes=39; box_rects=39; median_lines=39; missing_labels=0; algorithm=(n-1)*p linear interpolation |
| latency_histogram | PASS | bins=30; bin_total=13580; request_rows=13580; bar_rects=30 |
| request_throughput | PASS | categories=39; missing_categories=0; missing_values=0 |
| retry_amplification | PASS | categories=39; missing_categories=0; missing_values=0 |
| scenario_comparison | PASS | categories=39; missing_categories=0; missing_values=0 |
| scenario_execution_timeline | PASS | items=42; missing_labels=0; timestamps_ordered=True; skipped_included_as_skip_timestamps=3 |
