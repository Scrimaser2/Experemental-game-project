# Architecture qualification

Method: run the unchanged `./gradlew architectureCheck` on the exact implementation revision, then compare the reported graph to the 5.4.4 closeout baseline. No architecture rule, allowlist, threshold or policy file was changed.

## Baseline (5.4.4 closeout)

- Combined production graph: 813 classes, 12 exact packages, 30 edges, 0 exact and 0 logical SCCs.
- Renderer scope: 38 classes.
- Dependency direction: `rendering -> core`, `research -> core, rendering`, `lwjgl3 -> core, rendering`, `android -> core, rendering`; `core` has no project dependencies.
- 5.3 historical matrix: 12 PASS / 13 PARTIAL / 0 NOT_ENFORCED (unchanged).

## Candidate

`./gradlew architectureCheck --rerun-tasks --continue --no-daemon` on `3851844`: **EXIT 0** (`raw/architecture/final-architectureCheck.log`).

| Measure | Baseline (5.4.4) | Candidate | Delta |
|---|---:|---:|---:|
| Combined production classes | 813 | 816 | +3 |
| Exact packages | 12 | 12 | 0 |
| Package edges | 30 | 30 | 0 |
| Exact SCCs | 0 | 0 | 0 |
| Logical SCCs | 0 | 0 | 0 |

Per module: core 708 classes / 8 packages / 13 edges; rendering 41 classes / 10 packages / 3 edges (renderer 38 -> 41); research 17 / 10 / 6; lwjgl3 49 / 11 / 8; android debug 1 and release 1 / 11 / 1. The +3 renderer classes are `TerrainTilePainter`, `MaterialTilePainter` and the file facade holding the shared tile constant; no package or edge was added.

Other actual results: `logicalDependencyArchitectureCheck` analyzed 708 compiled core classes with no package SCCs or forbidden directions; `ARCH-012` scanned 1185 production classes across 7 scopes against 147 test/verification-only classes; `ARCH-002/016/017` scanned 229 core source files and 1076 compiled class files with no graphics dependency; `ARCH-019` module direction OK; `ARCH-022` root layout OK; `ARCH-015` analyzed 708 kernel classes; spatial scopes analyzed 74 spatial, 36 streaming, 2 regionalProvider, 22 canonicalTerrain, 89 globalHydrology, 458 geography and 178 regionalGeneration classes. The headless pin recomputed to `7d4dcedb...` and its six negative controls plus the permitted control all produced their own results.

First attempt note: the initial run failed only because the isolated worktree had no git-ignored `local.properties`; the two checks that read `sdk.dir` (`:repositoryGraphArchitectureCheck`, `:core:internalApiArchitectureCheck`) reported the missing SDK. Adding the worktree-local ignored file with the same SDK path fixed the environment; no source or rule changed. The failed attempt log is retained (`raw/architecture/attempt1-missing-local-properties.log`).

## Interpretation rules applied

- The absolute class count is not treated as a requirement: the two extracted painting helpers are legitimate production classes in the existing `com.dungeonMaster.generation` package of the `rendering` module.
- Allowed direction is checked, not assumed: no `core -> rendering`, no `rendering -> lwjgl3`, no research dependency in renderer production code.
- Every new class is discovered by the existing automatic scope discovery; no per-class allowlist entry was added.
- Public ABI: source-level public signatures of `TileResolver` and `MenuScreen` are identical before/after; the only JVM-visible additions are one Kotlin-internal mangled overload and compiler-synthetic accessors (see `raw/abi/`).
