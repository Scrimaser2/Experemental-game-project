# Bounded performance observations

**Outcome: `NOT_PROVEN`.** This is a bounded one-sample observation allowed by the owner-approved deferral; it is not performance qualification. No full historical campaign was run.

## Protocol

- Cases: seed 24301 `(10,19)` lake-free; seed 24301 `(9,14)` lake-bearing; seed 229668 `(13,18)` known unsatisfied.
- Modes: `uncached`, `shared-contracts`; one sample per case/mode, zero warmups and zero stabilization samples.
- Matching environment: OpenJDK 21.0.6, macOS x86_64, 8 processors, 2 GiB heap.
- Separate primary and diagnostic exports were used. Primary stage instrumentation was off; diagnostic stage instrumentation was on.
- Each export completed six rows with no truncation; 42 component hashes matched baseline/candidate.

## Raw primary medians (single observation)

| Case/mode | Baseline ms | Candidate ms | Baseline allocated bytes | Candidate allocated bytes |
|---|---:|---:|---:|---:|
| Lake-free, uncached | 804.476 | 939.606 | 663,636,256 | 651,300,072 |
| Lake-free, shared | 300.869 | 312.553 | 576,766,096 | 576,570,568 |
| Lake-bearing, uncached | 533.824 | 614.079 | 614,991,480 | 619,900,280 |
| Lake-bearing, shared | 346.228 | 358.049 | 580,413,528 | 582,377,992 |
| Known unsatisfied, uncached | 900.545 | 989.437 | 619,903,408 | 664,731,656 |
| Known unsatisfied, shared | 582.741 | 443.833 | 536,881,272 | 536,088,840 |

Single samples have no estimate of dispersion. These values support neither a regression nor an equivalence claim. Diagnostic outputs combine shoreline geometry and bathymetry; publication is not separately timed, and stage allocations are not measured.

## Historical performance status

- Regional routing historical performance: `BLOCKED_REPEATABILITY`.
- Historical performance deferral: `DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6`.
- Current lake phase observation: `NOT_PROVEN`.

Raw baseline/candidate CSV and compressed runtime evidence are retained in the archive.
