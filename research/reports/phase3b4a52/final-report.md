# Phase 3B.4a.5.2 — Architecture Enforcement Closure: final report

**Scoped verdict:** `PHASE_3B4A52_ARCHITECTURE_ENFORCEMENT_CLOSURE_COMPLETE`
**Parent verdict (unchanged):** `PHASE_3B4A5_ARCHITECTURE_AND_STATIC_ANALYSIS_PARTIALLY_ACCEPTED`
**Starting HEAD:** `af8a554588db7653153b05f44aa9e00382395e28` (verified actual; branch `main` tracking `origin/main`, only pre-existing untracked copy under `research/reports/phase3b4a3/` preserved untouched).

This subphase hardened the dependency analyzer against audit findings
AUD-51-01..06, turned ARCH-009 (internal API boundaries), ARCH-012
(production/test-helper isolation) and ARCH-015 (deterministic kernel
inputs) into executable, automatically discovered, fail-closed classfile
checks, expanded exact/logical graph analysis to every compiled production
module/variant, added public-signature and platform-leakage enforcement,
closed the shared static-fixture gaps of Section 15, and strengthened the
pinned headless gate (ARCH-024) with content-based artifact inspection.

Production code changed in exactly one place, for a demonstrated ARCH-015
violation: `TerrainResolutionProfile.PROFILES` is now wrapped in
`Collections.unmodifiableMap` (it was a public mutable `Map`). All numerical
production code is byte-identical in behavior: the 432-test suite and both
differential corpora reproduce their established hashes exactly (see
`global-differential-characterization.md`,
`regional-differential-characterization.md`). The headless verification
launcher (test source set, not production) was extended per AUD-51-05.

## Acceptance criteria

| ID | Result | Evidence |
|---|---|---|
| A01 | PASS | `baseline-revisions.md`, `architecture-scope-and-provenance-inventory.md`, `raw/checkpoint-a/` |
| A02 | PASS | Logical SCC fixtures (same-package cross-layer, 3-layer, acyclic) in `:core:logicalDependencyArchitectureCheck`; Core graph 0 SCCs |
| A03 | PASS | Coverage manifest + provenance hashes; ghost/duplicate/malformed fixtures; valid isolated class accepted |
| A04 | PASS | Per-class classification; mixed override fixture; Core directions preserved |
| A05 | PASS | Headless content controls (Android/research/test/unreadable/permitted); AUD-51-06 reconciled from raw files |
| A06 | PASS | `:core:internalApiArchitectureCheck` over derived internal families (geography 68, generation 29, spatial 7, streaming 8, runtime.terrain 1) + regionalstage/workspace rules; all fixtures executed |
| A07 | PASS | `:core:productionTestIsolationArchitectureCheck` (713 production classes vs 123 test-only identities) + resolved-classpath tool + isolated fixtures |
| A08 | PASS | `:core:deterministicKernelArchitectureCheck` member-aware scan of 617 kernel classes; Java/Kotlin/instrumentation/mutable-global fixtures with originating members |
| A09 | PASS | `repositoryGraphArchitectureCheck`: core/rendering/lwjgl3/research/android-debug/android-release per-module and combined (713 classes) graphs, 0 exact/logical SCCs |
| A10 | PASS | Public-signature + platform-boundary checks on Core contracts with direct/generic/inherited/desktop/Android fixtures; no unresolved production violation (ARCH-003/011/017/025 scoped results in rule matrix) |
| A11 | PASS | Section 15 mechanisms exercised: streaming platform fixture, isolated research/test/graphics module fixtures, layout fixtures, signature fixtures |
| A12 | PASS | All checks auto-discover compiled classes, share one analyzer/policy path for fixtures and production, emit JSON diagnostics, wired into `architectureCheck`/`check` |
| A13 | PASS | 432 functional tests (287/86/29/30), 0 failures/errors/skips; Android debug+release Kotlin compilation; 26 benchmark infrastructure tests |
| A14 | PASS | Global 18/18 and regional 163/163 exact (hashes identical to established values); retained-state suite unchanged; historical Legacy evidence retained (no Legacy/world-generation production change — see `ownership-and-legacy-regression.md`) |
| A15 | PASS | All architecture gates pass; every old/new negative control detected |
| A16 | PASS | Detekt per-scope counts identical to baseline (92/167/238/18/7/0/0); multiplicity-aware reconciliation: 0 added, 0 removed, 1 line relocation |
| A17 | PASS | Root `check --continue` fails only on the three inherited Detekt aggregates (`:core:detekt`, `:research:detekt`, `:rendering:detekt`); no performance campaign run |
| A18 | PASS | This report set, `architecture-qualification-matrix.md`, `manifest.json`/`manifest.sha256`, compact archive and standalone exports (see `reproduction.md`) |

## Rule status distribution

Previous audited distribution: **9 PASS / 14 PARTIAL / 2 NOT_ENFORCED**.
Current full-rule distribution: **12 PASS / 13 PARTIAL / 0 NOT_ENFORCED**
(ARCH-001, ARCH-003, ARCH-012 promoted on repository/Core-contract evidence;
ARCH-009, ARCH-010, ARCH-011, ARCH-015, ARCH-025 remain PARTIAL at full-rule
scope with scoped PASS recorded — see `architecture-qualification-matrix.md`).
No PASS was inferred from tool existence alone; each promotion names its
analyzed scope, mechanism and negative evidence.

## What did not change

- No Detekt configuration, threshold, baseline, suppression or analyzed
  source set was changed. Inherited findings remain (263 report-level /
  284 unique); root `check` still fails only on them. This subphase is not
  authorization to tolerate that debt permanently; the parent-phase target
  remains a green root `check`.
- Historical performance statuses are preserved verbatim:
  `BLOCKED_REPEATABILITY` (routing), `NOT_PROVEN` (lake), deferral to
  Phase 3B.4a.6, current hydrology performance `NOT_PROVEN`. No performance
  campaign was run.
- Historical evidence directories (phase3b4a51 and earlier) are unchanged;
  the AUD-51-06 correction is recorded only in this subphase's reports.
- No push was performed. The pre-existing unrelated untracked file in
  `research/reports/phase3b4a3/` was preserved.

Next task (not started here): **Phase 3B.4a.5.3 — Core Production Complexity
Reduction**.
