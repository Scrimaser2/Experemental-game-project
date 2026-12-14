# Remaining debt (after Phase 3B.4a.5.1)

Scoped verdict reached; the following remain open and are **not** claimed closed:

- **Detekt**: 263 report-level / 284 unique inherited findings; root `check`
  therefore still fails on `:core:detekt`, `:research:detekt`,
  `:rendering:detekt`. Core Main/Research complexity remediation belongs to later
  subphases. No finding was suppressed, baselined or re-scoped here.
- **ARCH-001 / ARCH-010 (repository-wide)**: PARTIAL. The permanent cycle/direction
  gate covers compiled Core main production classes only; rendering/lwjgl3/
  android/research-module package graphs are not SCC-qualified by it (existing
  renderer-scoped gate preserved). Extending scopes is future work.
- **ARCH-009** (internal package API): NOT_ENFORCED — Phase 3B.4a.5.2.
- **ARCH-012** (production excludes test helpers): NOT_ENFORCED — 3B.4a.5.2.
- **ARCH-015**: PARTIAL — mutable global state, Kotlin default randomness,
  implicit environment inputs and instrumentation-only time access are not fully
  enforced; complete deterministic-input closure is 3B.4a.5.2 (§23 boundary).
- **Other PARTIAL rules** (003, 006–008, 011, 013, 014, 020, 021, 023, 025):
  unchanged gaps as recorded in the qualification matrix.
- **Performance**: routing `BLOCKED_REPEATABILITY`, lake/current hydrology
  `NOT_PROVEN`, deferral to Phase 3B.4a.6 stands; allocation regimes and
  benchmark telemetry issues unresolved.
- **Legacy Flow**: equivalence proven on the three-seed corpus only;
  `UNSUPPORTED_TERMINAL` does not occur there. No universal claim.
- **Headless/GPU**: ARCH-024 qualifies graphics-free Core execution only;
  renderer/GPU-driver behavior unverified.
- **FQCN compatibility**: external (out-of-repository) consumers of the six moved
  FQCNs must recompile; documented in `boundary-correction-map.md`. No in-repo
  consumer remains on the old names (proven by full compilation).
- **Historical report discrepancy**: Phase 3B.4a.5 `remaining-debt.md` understates
  its final rerun evidence; preserved unchanged, reconciled in
  `baseline-revisions.md`.

Next subphase (not started): **Phase 3B.4a.5.2 — Architecture Enforcement
Closure** (ARCH-009, ARCH-012, complete ARCH-015, remaining static mechanisms).
