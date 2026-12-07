# Static analysis

Detekt configuration and thresholds were left unchanged; no baselines or suppressions were added.

## Current findings

| Scope | Findings | Result |
|---|---:|---|
| Core main + research (`:core:detektMain`) | 137 | Fails on existing geographic/research debt. |
| Scoped spatial/streaming orchestration | 5 | Does not meet the zero-finding target. |
| Rendering main (`:rendering:detektMain`) | 7 | Existing unrelated menu/tile-rendering findings. |
| Desktop main (`:lwjgl3:detektMain`) | 7 | Existing unrelated diagnostic launcher/HUD findings. |
| Repository `check` | 284 on preceding full-check run | Fails in `:core:detekt`; latest source changes only extract hashing/qualification. |

The scoped findings are:

- `ChunkStreamingManager`: `TooManyFunctions` (30 functions).
- `ExperimentalChunkSnapshot` constructor: `LongParameterList`.
- `ExperimentalChunkGenerator.generate`: cyclomatic 43, cognitive 56, 150 lines (`LongMethod`).

The previous core source Detekt run reported 140 total findings; current core reports 137. The generator and snapshot signature remain the main unresolved spatial issues. Newly extracted `ChunkCandidateSelector`, `ChunkInterestReconciler`, `ChunkDependencyResolver`, `SpatialSnapshotFingerprintBuilder` and `SourceQualificationPolicy` have no current Detekt findings.

## Interpretation

The previous implementation's reported generator/reconcile complexity (cognitive 79/73, cyclomatic 58/50) is materially reduced through responsibility extraction; the current manager no longer has the old monolithic `reconcile` method. The remaining scoped findings mean static-analysis acceptance is partial. Repository-wide `check` is not reported as passing.
