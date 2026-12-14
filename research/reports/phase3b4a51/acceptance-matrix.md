# Phase 3B.4a.5.1 acceptance matrix

Scoped verdict: `PHASE_3B4A51_LOGICAL_DEPENDENCY_AND_REGIONAL_BOUNDARY_CLOSURE_COMPLETE`.
All conditions are evaluated within the declared scope of this subphase.

| ID | Condition | Result | Executable evidence |
|---|---|---|---|
| A01 | Actual baseline revisions, source sets, class inventory and graph extraction reproduced | PASS | HEAD verified `a0a2b89`; 617 compiled Core main classes, 8 exact packages, 13 edges, 74/317 pair reproduced exactly (`raw/baseline/jdeps-core-main.txt`, `raw/baseline/class-inventory.txt`) |
| A02 | Previous SCC detected by the new production analyzer before correction | PASS | Analyzer + Gradle task run pre-correction failed with the real cycle `geography -> regionalstage -> geography` and representative edges (`raw/baseline/analyzer-gradle/`) |
| A03 | Full Core production exact/logical graph has no forbidden SCC after real boundary correction | PASS | Post-correction report: 617 classes, 0 SCCs, `geography -> regionalstage` = 0 (`raw/after/analyzer/report.md`) |
| A04 | No newly introduced forbidden direction or hidden replacement cycle; explicit regional layer policy | PASS | Logical policy (geography ↛ regional.*, regional.stage ↛ regional.orchestration, generation ↛ geography/regional.*, lower packages ↛ regional.*) passes on the full graph; orchestrator inner classes classified by prefix override |
| A05 | Automatic discovery, meaningful positive/negative fixtures, cycle diagnostics and scope failure detection | PASS | 15 analyzer unit tests + 12 compiled fixture scenarios inside the mandatory task, including production-policy forbidden-edge and unclassified-package fixtures, empty-scope and unresolved-internal failures |
| A06 | Mandatory architectureCheck/check integration; previous scoped and renderer gates preserved | PASS | Root `architectureCheck` depends on `:core:logicalDependencyArchitectureCheck`; Core `check` depends on it plus headless/deterministic/spatial gates; `:core:spatialStreamingArchitectureCheck` and `:lwjgl3:terrainRendererArchitectureCheck` pass with updated RG FQCN |
| A07 | GH25 retained inventory/audit state and RP24 actual retained contract/shared-contract objects verified; RD22 preserved | PASS | Modified retained-contract tests pass in the final 432-test suite (`ownership-and-publication-verification.md`) |
| A08 | Actual historical-vs-candidate Legacy Flow run on three seeds, compatible schemas and no unexplained difference | PASS | Isolated `51c863a` worktree vs candidate, identical harness: 32,003,590-byte outputs byte-identical, SHA-256 `aadaa5d1…` both sides (`legacy-flow-cross-revision.md`) |
| A09 | Pinned headless result enforced, graphics-free runtime and negative controls verified | PASS | Default payload/fingerprint pinned; both negative controls detected; Adoptium 21.0.6 (`headless-runtime-verification.md`) |
| A10 | 18/18 global and 163/163 regional exact observations preserved; pinned identities and restrictions unchanged | PASS | Extracted files byte-identical to Phase 3B.4a.421; SHA-256 `3f66bda9…` and `0305a74f…` unchanged (`raw/final/differential/`) |
| A11 | Complete unfiltered functional suites pass; Android compiles; benchmark infrastructure tests pass | PASS | 432 tests / 67 suites / 0 failures (`--rerun-tasks`); `:android:compileDebugKotlin` PASS; benchmarks 26/26 PASS |
| A12 | No new unresolved Detekt findings, no weakened configuration/scope, existing zero-finding modules remain green | PASS | Identical per-scope counts; normalized identity diff 0 added / 0 removed (lwjgl3 baseline note in `static-analysis-before-after.md`); lwjgl3 and android remain 0 |
| A13 | Root check executed and all failures attributed precisely; only identified inherited Detekt debt may remain | PASS | `./gradlew check --continue` fails only on `:core:detekt` (238), `:research:detekt` (18), `:rendering:detekt` (7); logical/headless/spatial/deterministic gates execute inside it |
| A14 | Evidence, final revisions, complete matrix, raw artifacts, archive integrity and limitations recorded | PASS | This directory + `manifest.json`/`manifest.sha256`, compact ZIP and standalone exports under `~/Desktop/rpg_dev/` |

Parent Phase 3B.4a.5 remains `PHASE_3B4A5_ARCHITECTURE_AND_STATIC_ANALYSIS_PARTIALLY_ACCEPTED`:
full acceptance still requires zero Detekt findings and qualification of the
remaining architecture rules (notably ARCH-009, ARCH-012 and the PARTIAL set).
