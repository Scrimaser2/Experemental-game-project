# Geometry preparation contracts

`RegionalLakeGeometryPreparationTest` invokes the production preparation stage. The only new seam is an internal terrain sampler whose default delegates directly to the existing `HierarchyPhase3A.sampleTerrain` call with the original configuration amplitudes.

## Lake-free fast path

An empty authoritative lake inventory is passed through actual preparation. It returns no footprints, keeps the 4× refinement and 256×256 derived dimensions for a 64×64 parent region, reports 62.5 m fine cells, allocates a zero-length terrain overlay and calls the sampler zero times. Graph water-surface metadata remains available even without a local footprint.

## Fractional preparation

The actual stage filters a zero-area record and a zero-fraction record, preserves the remaining logical ID, parent fraction and owner, and passes its fractional parent through the real footprint refiner. The clipped region produces 15,625 m² authoritative and refined area, zero discrepancy, valid geometry and exact L1 coverage. The stage returns the graph water surface and the 4× fine grid. The recording sampler calls the real terrain kernel; every coordinate and every resulting sample is asserted.

## Adjacent and partial-edge geometry

Two adjacent 250 m regions prepare the same authoritative logical ID and water surface. Their clipped areas sum to the authoritative clipped 15,625 m²; the global physical parent owner remains the west region in both fragments.

A synthetic 351×351 world gives the last 14 km-wide region a lake parent at index 349. Actual preparation and shoreline construction produce a 224×256 fine grid at 62.5 m resolution, 250,000 m² conserved area, non-empty shoreline geometry and segments within the edge-region bounds. This is synthetic orchestration evidence; it does not claim a procedural full-generator edge-lake scenario.
