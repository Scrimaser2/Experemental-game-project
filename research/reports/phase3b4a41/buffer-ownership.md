# Buffer ownership

| Buffer | Allocation / mutation owner | Publication boundary |
|---|---|---|
| Parent and original elevation arrays | `RegionalElevationFieldBuilder` | Passed into final result as owned arrays, as before. |
| Parent-to-child map | One `generate()` call; source allocator writes owned parent mappings into it | Converted to result map during assembly. |
| Precipitation, losses, runoff | `RegionalSourceAllocation` allocates and mutates in inventory order | Arrays transferred to `RegionalTerrainResult`; not exposed to unrelated stages. |
| Per-child source provenance and per-parent terms | `RegionalSourceAllocation` creates ordered maps/sets | Provenance copied to immutable result maps/sets; terms remain local diagnostics. |
| Crossing/port maps | `RegionalBoundaryPreparation` creates mutable per-call maps; adaptive route logic can revise assignments | Port values are materialized into result objects after routing. |
| Adaptive route anchors/terminals | `generate()` owns mutable arrays during route repair | Copies are passed to snapshot assembly. |
| Drainage arrays | `RegionalDrainageResolver` returns result-owned arrays | Conditioned elevation and drainage result transferred unchanged. |
| Hash/report buffers | Research benchmark only | Not passed to production generation or authoritative result. |

No shared workspace or reusable primitive pool was introduced. The extracted source allocator allocates the same three `DoubleArray`s and per-child collection buffers that the original block allocated. Performance samples show <2% allocation deltas in shared-contract mode, but single samples do not establish an allocation trend.
