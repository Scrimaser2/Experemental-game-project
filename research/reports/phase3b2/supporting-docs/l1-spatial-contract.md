# L1 Spatial Contract

`L1SpatialContract` wraps `RegionalTerrainProvider` without exposing its mutable result arrays. Point queries use safe indexed reads and reuse one `RegionalTerrainSnapshot` per chunk request. Bulk copies remain available for callers that need ownership of an array.

Coordinates are finite meters from world origin. Region and base-cell ownership are half-open with east/north ownership at exact internal boundaries; only the maximum world edge is closed. Lookup rejects out-of-world coordinates. Base terrain is sampled by floor-owned L1 cell with no interpolation. Adaptive observations are separately exposed as refined-cell ID, absolute position, cell size, original and conditioned elevations, and region qualification status.

Capability states distinguish available, partially qualified, unsupported, unsatisfied, not evaluated, and not applicable. A regional `PASS` is scoped to the regional source checks and does not qualify every component. Lake-free regions mark lake geometry not applicable. Lake-bearing regions retain explicit shoreline/bathymetry restrictions. An unsatisfied source remains unsatisfied in L2.

River crossings preserve source coordinates, direction, flow value, and available adaptive connector geometry. Source/destination region IDs are included only when present in the authoritative spatial-flow port. No missing route geometry or flow is fabricated.
