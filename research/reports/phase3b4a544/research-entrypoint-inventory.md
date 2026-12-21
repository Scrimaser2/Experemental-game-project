# Research entrypoint inventory (5.4.4)

Date: 2026-12-21. Discovered from the actual `core/build.gradle` `researchRunners`
registration (18 `:core` JavaExec tasks), `research/build.gradle` (3 standalone
tasks) and the runners' own argument parsers. This is the current inventory; the
machine-readable execution matrix is `research-execution-matrix.csv`.

## `:core` research tasks

| Task | Source-defined corpus / mode | 5.4.4 status |
|---|---|---|
| `terrainResearch` | default `--count=200 --png=true` (200 seeds, PNG on) plus practical-effects and report-from modes | NOT_RUN_FULL: 5.4.1 carried 3-seed PNG-on/off receipts; full default corpus not run in this session (resource budget) |
| `terrainNoiseResearch` | 200-seed A–F, `--pilot=false` | CARRIED_VERIFIED: 5.4.3 regenerated 200-seed archive; six inputs + manifest hashed in this phase |
| `terrainFlowResearch` | full = 200 fixed evaluation seeds × 2 terrain configs × D8/D∞ × 5 repeats | NOT_RUN_FULL: prior 2-seed FLOW_ONLY carried; D∞ exactness is separately covered by the raw-bit harness |
| `terrainFlowPerformanceResearch` | functional protocol | CARRIED (no performance campaign authorized) |
| `terrainFlowScalingResearch` | 175/350/700 protocol | CARRIED (no performance claim) |
| `terrainPhase2BCompatibility` | 200 seeds, D8 | DONE current characterization; historical authentication BLOCKED (H01) |
| `terrainResolutionResearch` | default 200 seeds × sizes 175/350/700 × 2 detail modes, PNG on | NOT_RUN: prior bounded PNG-off carried; PNG-on missing-input diagnosis open |
| `terrainTopologyAudit` | real upstream 2D outputs | CARRIED (source unchanged outside Replay) |
| `terrainPhase2FResearch` | 2 seeds × 2 modes × both resolution pairs | CARRIED |
| `terrainHierarchyPhase3A` | fixed pilot | CARRIED |
| `terrainHierarchyPhase3A1` | default | CARRIED |
| `terrainHierarchyPhase3A1bImplementation` | default | CARRIED |
| `terrainHierarchyPhase3A2` | 5 seeds, 250 m, 16 km; default lake regions OFF | NOT_RUN_NEW_MODE: lake-region ON mode not executed in this session |
| `terrainHierarchyPhase3A2bReplay` | full 14-case, gzip 1-case, lake-61 pair | DONE: retained full/gzip trees revalidated with exact pins (see `replay-clean-revalidation.md`) |
| `terrainPhase3A4aOriginalStageCReplay` | five seed pairs | CARRIED (consumes unchanged hash signatures) |
| `terrainPhase3A4bRuntimeBenchmark` | five-file harness v2 | CARRIED (protocol only) |
| `terrainRegionalPartitionQualification` | 5 reference + 15 additional seeds × region sizes 16000/32000 | NOT_RUN_FULL: prior single-seed 24301 carried; 20-seed qualification not run in this session |
| `spatialStreamingBenchmark` | performance | DEFERRED to 3B.4a.6 / 5.5 (separately authorized) |

## `:research` standalone tasks

| Task | 5.4.4 status |
|---|---|
| `generateTerrainAtlas` | CARRIED (isolated staged assets, exact GDX native init) |
| `terrainAssetDiagnostics` | CARRIED |
| `terrainRendererMicrobenchmark` | DEFERRED to 5.5/6 |

## Dependency proof for carried evidence

`git diff --name-only c948725 c1dba86 -- core/src/main` is empty and outside
`Replay*` files `core/src/research` is unchanged, so every non-Replay entrypoint has
identical source and dependencies to its 5.4.1 receipt. This phase changes only
`ReplayProvenance.kt` (research provenance capture) and Python tooling/tests, so the
carry remains valid. No carried item is relabelled as a fresh run.

## Not inferred as mandatory

`spatialStreamingBenchmark` and `terrainRendererMicrobenchmark` are performance
scope deferred by the owner; they are not counted as missing functional modes.
