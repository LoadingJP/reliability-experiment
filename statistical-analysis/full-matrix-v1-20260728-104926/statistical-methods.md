# Statistical Methods

Percentiles use the runner-verified linear interpolation algorithm at `(n - 1) * p` on sorted values. Standard deviation is the sample standard deviation for n greater than one. Interquartile range is Q3 minus Q1. Coefficient of variation is sample standard deviation divided by mean and is left blank when the mean is zero, missing, or semantically inappropriate.

Throughput is `completed request observations / (max(end_time) - min(start_time))` in requests per second. Retry amplification is `observed Fraud calls / client request observations` when both values are documented. Duplicate HTTP request counts by idempotency key are `requests_with_key - distinct_keys`; blank keys are not treated as keys.

Effect sizes are descriptive absolute differences, ratios, and percentage changes. Percentage change is blank when the denominator is zero. Bootstrap confidence intervals use matched iteration-level differences, seed 20260730, and 1000 resamples. They describe uncertainty in the observed five-iteration system behavior and do not treat request rows as independent replications.

Formal hypothesis testing is not used because it was not predeclared in the protocol and broad testing across many scenario contrasts would create multiple-comparison risk with very low independent replication.
