# Performance observations - Phase 3B.4a.5.3

Historical statuses are preserved verbatim and are not re-measured in this subphase:

```text
Routing: BLOCKED_REPEATABILITY
Lake: NOT_PROVEN
Historical deferral: DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6
Current hydrology: NOT_PROVEN
```

No A/B/C benchmark campaign, VPS profiling, allocation measurement or repeatability claim
was performed (Phase 3B.4a.6 scope). Benchmark infrastructure and thresholds are unchanged;
the benchmark infrastructure tests are executed in Checkpoint H as a health check only
(`raw/final/` logs), which is not a performance measurement.

Deterministic work-count inspection for the structural changes (source-level, no timing
claim):

- No new per-cell/per-edge allocations in hot loops. The only allocation changes are:
  BiomeResolver's direction array hoisted from per-cell to per-call (strictly fewer
  allocations, same values); NoiseFields local per-cell closures replaced by sampler methods
  over once-created streams (fewer closure objects, identical arithmetic); grouped input
  objects are built once per call outside inner loops.
- Invocation counts preserved: lake equilibrium scans, routing searches (bounded by the
  same maxExpandedNodes), repair attempts (max 16), fine-grid sampling (64x64 -> 65,536
  samples only for lake-bearing regions; lake-free fast path preserved by the existing
  conditional allocation in lake geometry preparation), solver/partition/graph construction
  counts unchanged (same stage call graph, re-sequenced).
- No new demonstrated regression was observed in the functional/differential runs (wall
  times in the final logs are recorded for provenance only and are not used as evidence).

Conclusion: performance equivalence is **not proven** by this subphase - it remains
`NOT_PROVEN` / `BLOCKED_REPEATABILITY` with the owner-approved deferral to Phase 3B.4a.6.
A deferral is not a pass, and no new regression was demonstrated by the structural changes.
