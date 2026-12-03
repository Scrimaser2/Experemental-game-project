# Terrain Mesh Contract

`TerrainMeshBuilder` consumes an immutable `ExperimentalChunkSnapshot` and emits renderer-independent primitive arrays. It uses conditioned source elevations as an experimental visual surface, preserving the original and conditioned arrays in the snapshot. No geographic array is mutated and no physical conditioning or noise is applied.

Positions are chunk-local `(X, elevation-Y, Z)` floats; source coordinates and chunk bounds remain canonical Double meters. Vertex normals are area-weighted sums of triangle cross products and normalized. Winding faces upward. RGB is a diagnostic elevation tint, not a biome classification. Restricted source chunks carry an explicit flag for the renderer.

LOD selects source index strides 1/2/5 for nominal 25/50/125 m. The final row and column are always included, so terminal intervals may be shorter and non-square. Near uses the regular grid. Medium and far use a coarse interior and deterministic transition fans; every canonical source point is retained on all four boundaries so mixed LOD neighbors with shared samples have the same edge polyline. Meshes reject malformed, non-finite, non-monotone, undersized, or >65,535 vertex inputs. CPU arrays are deterministic for equivalent snapshot content and LOD.

The triangulation is visual reconstruction of containing-cell center values. It is not independently qualified physical terrain. Tests verify equal canonical boundary polylines and upward winding across all three LODs. This does not reconcile differing source elevations or replace visual GPU inspection.
