# Smoke test and local experiment budget

## Smoke run

Command (raw log in the external work directory `runs/smoke-01/`):

```
<corretto-23-arm64>/bin/java -Xms512m -Xmx2g -XX:+UseG1GC -XX:ActiveProcessorCount=6 \
  -Dterrain.benchmark.revision=00271df00ace3074c6c4ee8021ebed44d3897aeb \
  -Dterrain.benchmark.warmups=1 -Dterrain.benchmark.captureStages=true \
  -Dterrain.benchmark.cases=adaptive-routing -Dterrain.benchmark.stabilizationMillis=0 \
  -Dterrain.benchmark.isolated=false -Dterrain.benchmark.providerObservation=false \
  -Dterrain.research.export=FULL -Dterrain.research.fullBudgetBytes=67108864 \
  -cp <:core research runtime classpath> \
  com.dungeonMaster.terrainresearch.Phase3A4bRuntimeBenchmark <out> 2
```

Observed: exit 0 after 2m00s (dominated by the fixed world preparation; the
known-unsatisfied seed's conservative hydrology alone took 113.9 s).
`adaptive-routing` produced 2 samples per mode, all `PASS`; FULL export
`measurementsEvaluated=4`, `recordsPersisted=4`, `recordsTruncated=0`,
`exportComplete=true`.

Full-path check: the written `runtime-evidence.csv.gz` was re-read from disk,
parsed independently, and its `field-hashes.csv` was compared with the
historical C evidence (`preflight-C-r1-p2-20261210T111340Z`). All seven
components of sample 0 (`adaptive-routing`, `uncached`) are byte-identical to
the historical values, including `run_identity` and the aggregate
`RegionalStateFingerprint` SHA-256 `4ca5167d...`. The smoke sample is excluded
from the baseline series.

## Local experiment budget

- Declared limit: 120 minutes of measured process work, one predeclared pilot
  (this is the project limit for line L in this stage; it is not transferred to
  line H).
- Actual measured process time: smoke 2.0 min + fork1 1.9 min + fork2 2.4 min +
  fork3 1.8 min = 8.1 minutes.
- No run was discarded because of its result. All three forks are retained.
