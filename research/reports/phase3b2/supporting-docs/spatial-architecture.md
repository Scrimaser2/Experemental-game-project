# Spatial Architecture — Phase 3A.4d.1

The spatial adapter remains renderer-independent and derives its data from the existing bounded `RegionalTerrainProvider`. `L1SpatialContract` owns coordinate interpretation, indexed base-elevation reads, regional detail views, and capability propagation. `ExperimentalChunkGenerator` samples clipped absolute-coordinate grids and snapshots materialized geographic observations only. It does not own persistent entities, settlements, armies, simulation state, or renderer resources.

A chunk snapshot retains source region IDs/statuses, component capabilities, detached elevation arrays, explicit X/Y sample coordinates, source provenance per sample, water feature records, immutable boundary descriptors, spatial identity, and a deterministic content revision. Base L1 samples, adaptive nodes, and unavailable geometry remain distinct. Adaptive nodes do not define a continuous terrain field.

Snapshots copy incoming arrays and collections. Bulk elevation getters return detached arrays; scalar indexed getters avoid regional array copies. Public nested lists/maps are defensive, unmodifiable copies. Boundary descriptors include orientation, absolute positions, both elevation layers, sampled source regions/statuses, visible canonical crossing IDs, and boundary capability.

Water crossings preserve their canonical ID, absolute crossing position, direction, reported annual volume, qualification scope, endpoint regions when the source spatial-flow record supplies them, and only the available adaptive connector vertices. A complete river route is not implied. Adjacent chunk queries may both expose a boundary-touching feature with the same ID; owner region, shared-boundary visibility, and clipped lake bounds are explicit, and visibility is not duplicate flow ownership. Lake records are emitted only for chunk intersections with bounds derived from positive-area regional footprint cells. Shoreline and bathymetry remain unsupported for lake-bearing chunks.

Chunk suitability is explicit: `EXPERIMENTAL_BASELINE_ONLY` means the source passed its regional checks and the selected component contract is usable for research. It never means gameplay-ready or globally qualified. `UNSUITABLE` marks unresolved/unsupported source components.

Production geography generation and the Phase 3A.4a verdict are unchanged. Existing physical blockers include incomplete independent lake balances/cascades, unqualified shoreline geometry and regional seams, and the unchanged 100 m terrain displacement limit (203.621 m maximum in the established report).
