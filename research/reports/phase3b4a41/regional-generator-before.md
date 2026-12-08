# Regional generator before

Baseline source is commit `b0183f0247eba6f4d79bfb5b78b6c65695070eae`, which contains the reference implementation commit `b47918013c3dcfd1fcf7828262919be635c7f003`.

`RegionalTerrainGenerator.kt` contained 2,603 physical lines. `generate()` (historical Detekt report) had cognitive complexity 1,146, cyclomatic complexity 830, and 1,544 lines of code. It directly prepared spatial transfers and boundary child ownership, allocated source arrays, embedded base/adaptive/transit routing, invoked drainage and conditioning, routed lake spillways and shoreline fragments, computed accounting and qualification, and constructed the full result.

An independent pre-refactor five-case benchmark was recorded before editing. See `metrics/baseline/benchmark-summary.csv` and `metrics/baseline/phase3a4b-runtime-report.md`. It used one sample per case/mode; it is a reproducible snapshot, not a statistically reliable timing estimate.
