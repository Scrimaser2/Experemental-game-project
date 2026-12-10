# C-only repeatability analysis

## Gate outcome: FAIL — round 2

The first direct-JVM release used SUMMARY export and is preserved as invalid history. It evaluated 60 measurements per process but persisted only 20, so its rows cannot support repeatability. The corrected immutable release changed the export policy to FULL with a 64 MiB budget. Both corrected rounds produced complete, analyzer-valid samples and matching field fingerprints.

Round 1 used revision C (`08661c4dc1f9e730826fab9a6a65d7560fe43e43`), 10 warm-ups, 2,000 ms stabilization, and 10 samples per case/mode for RG03, RG04, and RG05. Its three processes persisted 60/60 rows with no truncation. Allocation medians for adaptive-routing were 573.60, 532.33, and 573.60 MiB uncached, and 561.20, 519.93, and 561.20 MiB with shared contracts. RG05 uncached wall medians had 9.96% max/min spread. The 5% gate failed.

The single approved adjustment raised warm-ups to 20 and kept stabilization at 2,000 ms. It did not change thresholds or any other run settings. Round 2 also had three successful, complete C processes:

| Process | Elapsed | Warm-ups | FULL rows | Truncated | Process |
| --- | ---: | ---: | ---: | ---: | --- |
| `preflight-C-r2-p1-20261210T122353Z` | 131 s | 20 | 60/60 | 0 | PASS |
| `preflight-C-r2-p2-20261210T122353Z` | 135 s | 20 | 60/60 | 0 | PASS |
| `preflight-C-r2-p3-20261210T122353Z` | 130 s | 20 | 60/60 | 0 | PASS |

## Round 2 threshold failures

The repeatability gate requires every listed relative spread to be at most 5%. Ten of 18 combinations failed:

| Case | Mode | Metric | Relative spread |
| --- | --- | --- | ---: |
| adaptive-routing | shared-contracts | wall time | 6.81% |
| adaptive-routing | shared-contracts | thread CPU | 8.64% |
| adaptive-routing | shared-contracts | allocated bytes | 13.23% |
| adaptive-routing | uncached | thread CPU | 7.11% |
| adaptive-routing | uncached | allocated bytes | 12.92% |
| known-unsatisfied | shared-contracts | allocated bytes | 7.19% |
| known-unsatisfied | uncached | allocated bytes | 6.30% |
| lake-bearing-scoped-balance | shared-contracts | wall time | 5.15% |
| lake-bearing-scoped-balance | shared-contracts | allocated bytes | 12.40% |
| lake-bearing-scoped-balance | uncached | allocated bytes | 11.75% |

The other eight combinations passed. Field fingerprints passed across all six corrected runs. Thus the raw data is valid and comparable as evidence, but process-level repeatability is insufficient to proceed with A/B/C performance ratios.

## Stop condition and retained evidence

The adjustment approval note required stopping if round 2 did not pass. No A/B/C comparison process was started. The corrected campaign retained six valid repeatability runs, zero invalid attempts, and 12.116667 process minutes.

The R2 archive is [phase3b4a41b3-results-20261210T123054Z.tar.gz](phase3b4a41b3-results-20261210T123054Z.tar.gz), SHA-256 `a876f179738765c50bb77a6560d4dd82de17baedac89f58c8d83b304a59f5843`. Its local analysis is [analysis/repeatability-r2-corrected/acceptance-report.md](analysis/repeatability-r2-corrected/acceptance-report.md) and [analysis/repeatability-r2-corrected/analysis.json](analysis/repeatability-r2-corrected/analysis.json). Earlier analyses and the initial SUMMARY archive remain intact as history.
