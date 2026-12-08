# Geography architecture after

The framework boundary and physical algorithms remain unchanged. `RegionalElevationFieldBuilder` now owns exactly the former early row-major sampling block and transfers two newly allocated primitive arrays to its caller without copying. `RegionalTerrainGenerator.generate` still owns the remaining transfer, source allocation, route, drainage, adaptive, lake, accounting, validation and assembly stages.

The new boundary is test-backed by exact fingerprint equality for the seed 24301 region 0,0 fixture. This is a safe low-risk first extraction, not acceptance of the overall generator architecture. The method remains the central God Object and the major hydrology hotspots remain unchanged.
