# Regional lake orchestration architecture

# Lake orchestration before extraction

At task baseline `3f1115075dffcda0276b7c8e6302c9312f586ad5`, `RegionalTerrainGenerator.generate` owned the regional interleaving and also directly implemented these lake-specific blocks:

- Authoritative physical inventory filtering, fractional footprint refinement, water surfaces, and conditional 4× terrain overlay.
- Logical lake terminal registration and distinct-lake coarse-cell collision failure.
- Cascade transfer ID indexing, external spillway import mutation, and cascade crossing volume attribution.
- First-cascade routing destination overrides and logical lake destination mapping.
- Measured internal overflow, source compatibility checks, shared imported-flow mutation, and conditional drainage recomputation.
- Fine-cell shoreline candidate selection, contour construction, initial bed reconciliation, and independent flood measurement.
- Wet and dry bathymetric reconciliation against hydrology correction, followed by another independent flood measurement.
- Cascade-aware port flows, lake water balance contributions, lake inflow attribution, physical port graph edges, lake graph assembly, and ordered shoreline diagnostics.

The mathematical kernels already existed in `RegionalLakeFootprintRefiner`, `RegionalLakeWetSubcellSelector`, `RegionalLakeShorelineRasterizer`, `RegionalLakeTerrainFloodMeasurer`, `RegionalLakeBathymetryAuditor`, `RegionalLakeGraphAssembly`, `RegionalLakeGraphValidator`, and `LakeCascadePortFlowResolver`. The extraction target was their orchestration and coupled state mutation, not new physical algorithms.

The actual control order was interleaved: destination preparation precedes routing workspace ownership; base drainage precedes measured overflow; valid overflow may change imported routing volume and trigger a second drainage resolution; repair then completes before routing publication; shoreline geometry, bathymetry, flow evidence, graph validation, and qualification consume the resulting observations.

---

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
