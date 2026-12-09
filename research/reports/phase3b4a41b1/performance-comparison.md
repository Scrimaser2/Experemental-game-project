# Performance comparison

Ratios below are C/A median elapsed time per block; range shows all three blocks, preserving outliers.

| Scenario | Mode | Median ratio | Range | Reading |
|---|---|---:|---:|---|
| Adaptive | shared | 0.992 | 0.987–1.553 | Overall near parity; block-three +55.3% outlier. |
| Adaptive | uncached | 0.963 | 0.909–1.864 | Median faster; block-three outliers. |
| Known unsatisfied | shared | 0.943 | 0.802–0.959 | C faster on medians; restriction preserved. |
| Known unsatisfied | uncached | 0.924 | 0.923–1.066 | No persistent regression. |
| Lake-bearing | shared | 0.952 | 0.948–1.033 | Near parity/improvement. |
| Lake-bearing | uncached | 0.970 | 0.943–1.021 | Near parity. |
| Lake-free | shared | 1.042 | 0.924–1.220 | Median +4.2%, one block +22%. |
| Lake-free | uncached | 0.985 | 0.934–1.000 | No persistent regression. |
| Spatial transit | shared | 0.980 | 0.940–1.094 | No persistent regression. |
| Spatial transit | uncached | 1.017 | 0.982–1.065 | No persistent regression. |

These are descriptive medians across only three blocks, not a significance test. Final-C-only adaptive medians improved relative to C block three by 35.7% shared and 44.2% uncached; allocation medians were stable within 0.01%. This fails to reproduce that block's timing but has no concurrent A/B control. Exact per-case summaries/raw samples are in this directory. Result: `INCONCLUSIVE`, because material one-block outliers remain unexplained.
