# Lake orchestration after extraction

At the candidate source revision, `RegionalTerrainGenerator.generate` retains the interleaved coordination and existing public `RegionalTerrainResult` publication. The extracted implementation has these bounded owners in `geography.regionalstage`:

| Component | Owned operation | State/output boundary |
|---|---|---|
| `RegionalLakeGeometryPreparation` | Authoritative footprint projection, surface lookup, lake-free 4× overlay | Returns prepared footprint/surface/grid values; overlay array is borrowed downstream and is not published |
| `RegionalLakeTerminalPreparationStage` | Sorted terminal-to-logical-lake mapping and coarse-cell collision result | Mutates terminal set only after collision scan succeeds |
| `RegionalLakeCascadePreparation` | Canonical parent raster transfer indexing | Returns segment and first-crossing maps |
| `RegionalLakeSpillwayPreparation` | External imports and cascade crossing attribution | Mutates the existing imported/expected/terminal and lake attribution maps in place |
| `RegionalLakeRoutingDestinationIntegration` | Lake terminal anchors, first cascade override, logical destination integration | Mutates the existing route ownership arrays/maps before `RegionalRoutingWorkspace` construction |
| `RegionalLakeSpillwayFeedback` | Measures overflow against the completed base drainage, validates outlet compatibility, updates shared imports, conditionally resolves drainage again | Returns feedback outcome and preserves partial per-lake mutation semantics |
| `RegionalLakeShorelineConstruction` | Wet selection, contour, initial bed, independent terrain flood | Returns completed shoreline geometries |
| `RegionalLakeBathymetryReconciliation` | Wet/dry terrain audit under the common displacement budget and final independent flood measurement | Returns audited shoreline geometries |
| `RegionalLakeFlowEvidenceBuilder` and `RegionalLakeWaterBalance` | Cascade-aware terminal/port flows, lake inflow, and lake accounting contributions | Return immutable evidence maps and scalar observations |
| `RegionalLakeGraphIntegration` | Physical port edges and lake graph assembly/validation | Returns graph plus validator evidence |
| `RegionalLakeShorelineQualificationEvidence` | Ordered shoreline first-failure evidence | Returns fractional footprint validity and the original first diagnostic |

No universal lake context or mutable lake workspace was introduced. Routing workspace ownership and publication remain with the existing routing boundary. New components remain in the automatically discovered regional-generation architecture scope.

Scoped acceptance is partial: architecture verification and focused tests passed, while the general characterization and LK matrix retain documented gaps and repository-wide Detekt remains failing.
