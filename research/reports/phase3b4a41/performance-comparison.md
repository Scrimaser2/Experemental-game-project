# Performance comparison

Both runs used identical five real cases, one warm-up and one measured sample per mode, 2 GiB max heap, JVM 21.0.6, OpenJDK 64-bit, macOS 26.3.1 x86_64, 8 processors. Context initialization is timed separately. Per-thread allocation counter was available. With one sample, the table is descriptive only.

| Case | Baseline shared-contract ms | Final shared-contract ms | Timing delta | Baseline allocated B | Final allocated B | Status |
|---|---:|---:|---:|---:|---:|---|
| RG01 lake-free (24301, 10,19) | 249.579 | 284.977 | +14.2% | 527,106,000 | 527,274,832 | Too few samples |
| RG02 transit (285101, 11,16) | 218.726 | 203.051 | -7.2% | 545,803,912 | 545,712,984 | Too few samples |
| RG03 adaptive (285101, 12,16) | 218.500 | 177.602 | -18.7% | 545,150,984 | 545,433,848 | Too few samples |
| RG04 lake (24301, 9,14) | 270.260 | 296.527 | +9.7% | 539,675,000 | 540,846,432 | Too few samples |
| RG05 unsatisfied (229668, 13,18) | 386.588 | 392.422 | +1.5% | 487,084,408 | 487,358,088 | Too few samples |

One timing goes above the 5–10% investigation band and one below it; no direction repeats consistently and only one sample exists. No performance regression or improvement is concluded. Allocation deltas are under 0.3% in this final run except RG02 (<0.02%); measurement variability remains uncharacterized. A repeated 5-sample comparison remains required for firm acceptance.

Complete CSVs: `metrics/baseline/benchmark-summary.csv`, `metrics/final/benchmark-summary.csv`, stage CSVs, and full `field-hashes.csv`. World/hydrology initialization is excluded from timed region calls.
