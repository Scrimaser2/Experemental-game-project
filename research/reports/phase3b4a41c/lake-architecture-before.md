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
