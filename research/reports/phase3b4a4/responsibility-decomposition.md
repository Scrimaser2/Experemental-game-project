# Responsibility decomposition

## Completed

| Component | Responsibility moved | Input/output boundary | Result |
|---|---|---|---|
| `RegionalElevationFieldBuilder` | Row-major parent L0 elevation and refined terrain sampling | world + bounds + spacing + amplitudes → owned parent/original `DoubleArray`s | Exact seed 24301 region fingerprint retained. |
| `ChunkStreamingManager` | Reservation/deferred admission and worker publication helpers | Existing request and entry ownership; internal helper boundaries | Admission/shutdown lifecycle corrections; new helpers in existing scheduler. |

## Not completed

No responsibilities were extracted from `ConservativeHydrologyResolver`, `EffectiveHydrologyGraphBuilder`, `RegionalDrainageResolver`, `RegionalLakeShoreline`, `AdaptiveRegionalRefinement`, or `ConservativeRegionPartitioner`. The largest method is still a large orchestrator with coupled local routing kernels. A broader split was withheld because one exact regional baseline does not provide the requested adaptive/lake/cross-region corpus; a giant mutable context would be a poor substitute.
