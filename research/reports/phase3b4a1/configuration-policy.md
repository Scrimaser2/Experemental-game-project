# Terrain configuration policy

The phase removes one duplicated semantic value: `TerrainConstraintDefaults.FEATURE_INFLUENCE_RADIUS_M` is shared by the default terrain attenuation configuration and the spatial chunk halo. The configured influence radius is included in `ChunkConfig`, streaming request identity, chunk content fingerprint and snapshot. `ReconstructedGameplayTerrainSurface` rejects a chunk whose captured halo is smaller than the surface's influence radius. The viewer bootstrap derives `ChunkConfig.constraintInfluenceRadiusM` from its `TerrainSurfaceConfig`.

The canonical normal derivative step now uses the surface detail wavelength and source-cell size, not `snapshot.sampleSpacingM`. A test compares normals across materialization profiles.

This does not centralize all world/viewer constants. World seed and extent, viewer LOD thresholds, camera/streaming radii and GPU budgets remain subsystem-specific configuration/defaults. No full configuration ownership audit across geographic generation, collision and rendering was completed.
