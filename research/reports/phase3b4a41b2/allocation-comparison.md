# Allocation comparison

Thread-allocated bytes were measured adjacent to the `generate` call boundaries and summarized per process before block matching. Unlike elapsed and thread CPU time, the Stage 1 allocation medians were stable across native C processes (max/min 1.0000–1.0017 across the six primary repeatability groups).

Every final C/A allocation median in the priority and full-corpus comparisons is no greater than 1.05, and every C/A 95% upper interval is below 1.10. No >10% C/A allocation regression was observed. In contrast, C/B medians for the six priority case/mode combinations are 1.061–1.079, and full RG01 shared-contract is 1.051. These show increased bytes relative to B, but C/A remains near A, so the data are consistent with B being unusually low in those runs. The cause is not isolated.

Allocation evidence is present in all four metrics in `performance/native-process-summary.csv`; matched allocations and ratios are in `native-block-comparison.csv` and `native-comparison-summary.csv`. Cached-provider lookup measurements are excluded from the generation gate.
