# Phase 3B.4a.5 final report

## 1. Scoped verdict

```text
PHASE_3B4A5_ARCHITECTURE_AND_STATIC_ANALYSIS_PARTIALLY_ACCEPTED
```

Targeted architecture and ownership work was implemented and verified, but the phase-wide
acceptance conditions are not met: static-analysis closure, all-25-rule qualification and the
logical package cycle remain open. No performance qualification was attempted.

## 2. Revisions

| Item | Value |
|---|---|
| Baseline / HEAD at start | `1bcf1398add879d5164b49284aa1b6e21ba517f0` |
| Branch | `main` |
| Phase checkpoint commit | `2842ecd` (Checkpoint B + architecture mechanisms; evidence is committed separately) |
| Working tree at start | one untracked preserved file in `research/reports/phase3b4a3/` |
| Push | none |

## 3. Architecture status distribution

**10 PASS, 13 PARTIAL, 2 NOT_ENFORCED** (historical 8 PASS, 13 PARTIAL, 3 NOT_ENFORCED,
1 NOT_RUN). ARCH-015 and ARCH-024 are newly qualified with executable positive and negative
evidence. Full matrix: `architecture-qualification-matrix.md`.

## 4. ARCH-001..025

| Rule | Status |
|---|---|
| 001 package/module cycles | PARTIAL (measured SCC `geography` ↔ `regionalstage`) |
| 002 core excludes screens/launchers | PASS |
| 003 graphics types in domain objects | PARTIAL |
| 004 runtime excludes research | PASS |
| 005 streaming independent of rendering | PASS |
| 006 canonical terrain independence | PARTIAL |
| 007 canonical collision independence | PARTIAL (collision subsystem incomplete) |
| 008 composition-root construction | PARTIAL |
| 009 internal package API | NOT_ENFORCED |
| 010 shared domain package direction | PARTIAL |
| 011 platform infrastructure isolation | PARTIAL |
| 012 production excludes test helpers | NOT_ENFORCED |
| 013 GPU resource ownership | PARTIAL |
| 014 authoritative spatial configuration | PARTIAL |
| 015 deterministic kernel inputs | **PASS** |
| 016 no graphics deps in core classpath | PASS |
| 017 no graphics symbols in core contracts | PASS |
| 018 production excludes research | PASS |
| 019 Gradle module direction | PASS |
| 020 framework-global access | PARTIAL |
| 021 GPU allocation/upload/disposal | PARTIAL |
| 022 repository root layout | PASS |
| 023 research output isolation | PARTIAL |
| 024 graphics-free headless execution | **PASS** |
| 025 platform dependencies in reusable runtime | PARTIAL |

## 5. Detekt before / after

| Task | Before | After |
|---|---:|---:|
| `:core:detektMain` | 92 | 92 |
| `:core:detekt` | 238 | 238 |
| `:core:detektResearch` | 167 | 167 |
| `:research:detekt` | 18 | 18 |
| `:rendering:detekt` | 7 | 7 |
| `:lwjgl3:detekt` | 4 | **0** |
| `:android:detekt` | 0 | 0 |
| Report-level total | 267 | **263** |

No suppression, baseline entry, threshold change or rule deactivation.

## 6. Functional test counts

Final complete suite (`--rerun-tasks --continue --no-daemon`, exit 0):

| Task | Suites | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| `:core:test` | 46 | 287 | 0 | 0 | 0 |
| `:core:researchTest` | 7 | 86 | 0 | 0 | 0 |
| `:rendering:test` | 6 | 29 | 0 | 0 | 0 |
| `:lwjgl3:test` | 8 | 30 | 0 | 0 | 0 |
| **Total** | **67** | **432** | **0** | **0** | **0** |

Android `:android:compileDebugKotlin`: PASS. Previous baseline 427/66; +5 new tests, none removed.

## 7. Differential results

| Corpus | Result |
|---|---|
| Global (6 components × 3 seeds) | **18/18 exact**, no expected hash changed |
| Regional RG01-RG07 both cache modes | PASS |
| RG01-PIN, RG05, RG06, RG07 pinned identities | Reproduced exactly |
| Canonical crossings `raster:22495:22321#crossing:0/1` | Reproduced |
| Request-order independence, retained stability | PASS |
| Legacy Flow differential (3 seeds) | Bit-identical to the historical oracle |

## 8. Headless execution

PASS - separate JVM, Eclipse Adoptium 21.0.6, runtime classpath without LibGDX/LWJGL/Android/
rendering/research, production world generation, hydrology, graph, partition, contract and
region `0,0` generation (`PASS`, 4 096 cells), fingerprint
`7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1`.

## 9. Residual ownership and Legacy Flow

- GH25: complete published-state inventory, buffer ownership, retained-instance execution - PASS.
- RP24: retained contracts across reversed rematerialization, shared-contract generation and an
  independent partition - PASS.
- RD22: partial-failure retention and shared-boundary conditioning isolation - PASS.
- Legacy Flow: historical last-occurrence oracle equals current propagation on all edges for seeds
  24301/285101/229668; negative control proves oracle sensitivity.

## 10. Important production changes

- `StreamingDiagnosticLauncher.render` extracted into cohesive responsibilities (view update,
  chunk tiles, boundary overlays, HUD); behavior-preserving, module Detekt now 0.
- New verification infrastructure: ARCH-015 bytecode invocation scan, ARCH-024 graphics-free
  headless runtime task, both wired into `check`.
- No numerical kernel was modified.

## 11. Preserved numerical invariants

No production numerical algorithm changed, so fingerprints, arithmetic order, traversal order,
random consumption, thresholds and tolerances are structurally preserved. The complete functional
suite reproduced every pinned global and regional identity with zero failures.

## 12. Remaining limitations

See `remaining-debt.md`: Detekt findings, ARCH-001 cycle, ARCH-009/012 not enforced, partial rules,
GPU driver execution unverified, no performance qualification.

## 13. Git commits

- `2842ecd` - Close retained hydrology ownership evidence and add headless/deterministic architecture gates.

## 14. Canonical evidence path

`research/reports/phase3b4a5/`

## 15. Compact archive

```text
~/Desktop/rpg_dev/rpg-architecture-phase3b4a5-compact.zip
```

The archive contains the complete evidence directory plus `manifest.json` and
`manifest.sha256`. The archive checksum is published in the companion file
`rpg-architecture-phase3b4a5-compact.zip.sha256` and in the final agent response; it is not
embedded in this report to avoid a circular checksum dependency. Validated: ZIP integrity and CRC
(`testzip`), manifest path set equals archive payload set, every payload size and SHA-256,
manifest hash, JUnit totals (67 suites / 432 tests), and all pinned fingerprints/crossings present.

## 16. Standalone exports

In `~/Desktop/rpg_dev/`, byte-identical to the canonical reports:

```text
phase3b4a5-final-report.md
phase3b4a5-acceptance-matrix.md
phase3b4a5-architecture-qualification-matrix.md
phase3b4a5-architecture-dependency-graph.md
phase3b4a5-architecture-negative-fixtures.md
phase3b4a5-static-analysis-before-after.md
phase3b4a5-refactoring-responsibility-map.md
phase3b4a5-headless-runtime-verification.md
phase3b4a5-ownership-verification.md
phase3b4a5-legacy-flow-compatibility.md
phase3b4a5-global-differential.md
phase3b4a5-regional-differential.md
phase3b4a5-remaining-debt.md
```

## 17. Push

No push was performed.
