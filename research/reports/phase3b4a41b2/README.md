# Phase 3B.4a.4.1b.2 evidence

**Result:** `PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE`. No production code change was justified. The previous phase verdict remains unchanged.

## Review order

1. `final-report.md` — conclusion and limits.
2. `acceptance-matrix.md` — each mandatory gate.
3. `performance-comparison.md` — per-phase/per-case/per-mode ratios, intervals and block values.
4. `performance-uncertainty.md` and `anomaly-investigation.md` — variability and sample review.
5. `native-runtime-qualification.md` and `benchmark-methodology.md` — runtime and protocol.
6. `functional-verification.md` and `determinism-verification.md` — behavior and architecture.
7. `reproduction.md` — scripts and commands.

The `performance/` directory retains raw samples, per-process summaries, matched block results, field hashes, anomaly flags, runtime/class identity evidence, per-run manifests, host snapshots and two JFR profiles. JFR binary files are retained internally but omitted from the compact external bundle; selected event summaries are included there. `manifest.json` hashes the complete canonical report tree, excluding itself and `manifest.sha256`.
