# Numerical contract characterization - Phase 3B.4a.5.3

Characterization strategy (per checkpoint, before/after): the established differential
corpora are the primary contract - global 18 observations (6 schemas x 3 seeds) and regional
163 observations (RG01-PIN/RG01..RG07, both cache modes) extracted from JUnit `system-out`
in emitted order and hash-compared byte-exactly. They passed unchanged after every
checkpoint B-G. Focused suites per subsystem were run at each slice (lake solver, biome via
generation baseline, noise/world generation, hierarchy hash, routing RT fixtures, drainage
RD fixtures, lake LK fixtures, spatial, river metrics, snapshot/request-order retained tests).

Contracts explicitly re-verified (no tolerance was widened anywhere):

- Arithmetic/summation/traversal order: priority-flood parent assignment at discovery,
  stable descending sorts, elevation-sorted lake sums, sorted-parent coverage accumulation,
  edge-list-order river lengths, `sum()` insertion orders in failure-message assembly.
- Tie-breaking: cost-only priority queues (no new tiebreakers added anywhere), strict `<`
  relax comparisons, first-minimum spill selection, first-maximum candidate selection.
- Failure/null channels: lake solver `LakeNotFormed` vs `LakeEquilibriumFailure` messages,
  drainage partial results with `-2` sentinels and preserved partial mutations, routing
  reroute counters incrementing on both success and failure paths, independent-balance
  early-return null channels (all four), shoreline validation issue ordering and strings.
- Random consumption: continent layout draws copied verbatim (branch-specific draw counts);
  no seed derivation changed.
- Aliasing/ownership: retained-instance tests (GH25/RP24/RD22 families) pass unchanged;
  published results still never retain an active workspace; the routing workspace publish
  (alias-drop) point in the feedback order is unchanged; grouped drainage inputs are built
  outside inner loops by reference (no added copies).
- Timing instrumentation: checkpoint names/map keys and the null-guard pattern preserved;
  wall-time values are diagnostics only and never enter physical inputs (ARCH-015 scoped
  evidence in `deterministic-kernel-boundaries.md`).

First-divergence protocol: no divergence occurred in any checkpoint (all fingerprints exact
at every gate). The two transient anomalies found during development were structural, not
numerical: B's 9-parameter tracer constructor (Detekt lineage, fixed in-checkpoint) and the
D/E one-line LongMethod growths on pre-existing G-lineage methods (documented in
`static-analysis-finding-lineage.md`).

Performance guardrails: no per-cell/per-edge allocation was added to hot loops (the only
allocation change is hoisting BiomeResolver's per-cell direction array to per-call, and
replacing per-cell local noise closures in NoiseFields with sampler methods reusing the
once-created streams). No performance-equivalence claim is made; historical statuses are
preserved verbatim in `performance-observations.md`.
