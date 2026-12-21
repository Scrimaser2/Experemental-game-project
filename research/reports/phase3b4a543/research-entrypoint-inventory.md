# Research entrypoint inventory and execution matrix

Discovered from the actual `core/build.gradle` `researchRunners` registration
(18 `:core` JavaExec tasks) and `research/build.gradle` (3 standalone tasks), matching
the 5.4.1 discovery. `research-execution-matrix.csv` holds the machine-readable rows.

## Source-identity decision for carried evidence

`git diff --name-only c948725 c1dba86 -- core/src/main` is **empty**, and outside
`Replay*` files `core/src/research` is unchanged. Therefore every non-Replay
entrypoint has identical source and dependencies to its 5.4.1 receipt and that
evidence is carried under `evidence_class=CARRIED` (its original inputs, modes and
outputs are recorded in `research/reports/phase3b4a541/`). Replay is re-executed
fresh in this phase, and Phase 2B is regenerated.

## `:core` JavaExec research tasks (18)

| Task | 5.4.3 status | Evidence |
|---|---|---|
| `terrainResearch` | CARRIED | 5.4.1: 3 seeds, PNG on/off, report-from |
| `terrainNoiseResearch` | FRESH (200 seeds, A–F) | used for the Phase 2B regeneration; see phase2b report |
| `terrainFlowResearch` | CARRIED | 5.4.1 FLOW_ONLY D8+DINF; raw-bit D-infinity done separately |
| `terrainFlowPerformanceResearch` | CARRIED | protocol/artifact characterization only |
| `terrainFlowScalingResearch` | CARRIED | 175/350/700, no performance claim |
| `terrainPhase2BCompatibility` | FRESH | 200-seed regenerated archive, both sides |
| `terrainResolutionResearch` | CARRIED | 175/350 PNG off; PNG-on inherited failure documented |
| `terrainTopologyAudit` | CARRIED | on the reference 2D output |
| `terrainPhase2FResearch` | CARRIED | 2 seeds × 2 modes, both pairs |
| `terrainHierarchyPhase3A` | CARRIED | fixed pilot |
| `terrainHierarchyPhase3A1` | CARRIED | default |
| `terrainHierarchyPhase3A1bImplementation` | CARRIED | default |
| `terrainHierarchyPhase3A2` | CARRIED | 2 seeds, 250 m, 16 km |
| `terrainHierarchyPhase3A2bReplay` | FRESH | full 14-case clean-revision pair, gzip pair, lake-61 pair |
| `terrainPhase3A4aOriginalStageCReplay` | CARRIED | five seed pairs; consumes unchanged hash signatures |
| `terrainRegionalPartitionQualification` | CARRIED | seed=24301 mode |
| `terrainPhase3A4bRuntimeBenchmark` | CARRIED (protocol) | harness identity scope v2 unchanged: its five files do not include any Replay file |
| `spatialStreamingBenchmark` | NOT_RUN | performance qualification deferred to 3B.4a.6 |

## `:research` standalone tasks (3)

| Task | 5.4.3 status | Evidence |
|---|---|---|
| `generateTerrainAtlas` | CARRIED | isolated staged asset trees |
| `terrainAssetDiagnostics` | CARRIED | isolated staged asset trees |
| `terrainRendererMicrobenchmark` | NOT_RUN | renderer/performance scope deferred to 5.5/6 |

`terrainNoiseResearch` was executed with `--count=200 --pilot=false --png=false` and the
default A–F variant list on `1790b30`. Its performance rows are timing telemetry and are
not used for any speedup claim.

Note: `terrainFlowResearch`'s prior bounded run is not full default coverage; the
raw-bit D-infinity campaign in this phase is the dedicated exact qualification, and the
bounded mode is recorded as such rather than relabelled full.
