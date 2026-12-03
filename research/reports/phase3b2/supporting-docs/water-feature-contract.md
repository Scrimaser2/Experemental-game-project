# Water Feature Contract

River crossings retain canonical identity, absolute coordinates, source/destination regions when the source spatial-flow port provides them, direction, the source-reported annual volume, qualification scope, and only available adaptive connector vertices. This volume is source-reported; it is not an independent L2 flow measurement. A crossing point and connector fragment do not imply a complete river route. Physical continuity remains explicitly unqualified even when regional status is PASS.

`featureOwnerRegion` describes the source region where provided. `visibility` distinguishes interior features from shared-boundary visibility. Neighboring chunks may expose the same canonical ID; consumers must not sum duplicated visibility as separate flow. Geometry is not invented or connected across missing intervals.

Lake footprint bounds are derived from cells with positive flooded coverage. The chunk query emits a feature only for positive-area intersection, preserves the canonical lake ID, and supplies both regional footprint bounds and chunk-clipped bounds. It does not claim qualified shoreline or bathymetry. Lake terrain remains unsuitable for gameplay.
