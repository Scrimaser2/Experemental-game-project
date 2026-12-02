# Spatial Interest Contract

`SpatialInterestSource` has a stable `InterestSourceId` and supplies `SpatialInterest`: absolute world position in meters, active radius in chunks, prefetch radius, consumer priority, materialization profile, and prefetch toggle. The initial prototype uses one camera source; tests exercise multiple consumers. Radii select a square of chunk coordinates around the containing chunk. Chunk rectangles are clipped against world bounds; candidates wholly outside the world are excluded. Shared requests are keyed by materialization identity and retain interest while any compatible source requires them.

Interest affects geographic resource materialization only. Camera visibility does not govern authoritative world simulation.
