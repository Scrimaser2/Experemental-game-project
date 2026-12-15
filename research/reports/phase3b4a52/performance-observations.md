# Performance observations

Preserved exactly; no performance campaign, profiling, or optimization was
performed in this subphase:

```text
Historical routing performance: BLOCKED_REPEATABILITY
Historical lake performance: NOT_PROVEN
Historical performance deferral: DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6
Current hydrology performance: NOT_PROVEN
```

- No threshold, median-ratio criterion, confidence policy, or sample
  selection was changed. Historical RG03 allocation regimes and benchmark
  telemetry uncertainties are unchanged.
- The existing 26 benchmark infrastructure tests pass (infrastructure
  correctness only — not numerical performance qualification).
- The single production change (unmodifiable-map wrapper around a
  class-initialization-time lookup table) adds no per-call allocation or
  copy in any hot path: the wrapper is constructed once when the companion
  object initializes; reads (`getValue`) delegate to the same backing map.
  No equivalence claim beyond that structural fact is made.
- Verification-tooling cost (new gates) is build-time only and is not
  conflated with engine runtime performance; gates reuse one
  `jdeps`/classfile pass per scope where practical.
