# Performance observations

## Current phase

Current hydrology performance remains `NOT_PROVEN`. This phase added JUnit contract fixtures only; it did not change production code, run a matched before/after throughput or allocation benchmark, or introduce instrumentation.

The full test-suite elapsed time is not treated as a performance comparison: it mixes compilation, world setup, test ordering and execution modes. No statistical no-regression claim is made. The retained-world fixture intentionally generates two size-175 worlds and four partition/contract sets; its runtime is test cost, not a production benchmark.

No newly demonstrated production regression is known. Absence of a measured regression is not a pass.

## Preserved historical gate

```text
Historical routing performance: BLOCKED_REPEATABILITY
Historical lake performance: NOT_PROVEN
Historical performance deferral: DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6
Current hydrology performance: NOT_PROVEN
```

The owner-approved deferral is a risk authorization, not evidence that performance passed. Previous allocation regimes, repeatability failures, measurement-protocol limits, lake nonqualification and VPS telemetry issues remain for Phase 3B.4a.6. This task does not reopen that campaign or create a performance closure phase.

## Benchmark infrastructure

`python3 -m unittest discover -s benchmarks/tests -v` ran 26 tests successfully with exit 0. That validates the benchmark harness only; it does not execute or qualify hydrology performance.
