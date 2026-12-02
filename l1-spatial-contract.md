# L1 Spatial Contract

`L1SpatialContract` wraps `RegionalTerrainProvider`; callers do not need `GeneratedWorld`, the regional generator, or hydrology graph internals. It exposes world extent and bounds, deterministic region lookup, original and conditioned elevation, and component capability states.

Capability states are `AVAILABLE`, `PARTIALLY_QUALIFIED`, and `UNSUPPORTED`. Each capability can carry the source diagnostic. Regional status remains independently available on chunk snapshots. `PASS` means only the existing regional generation checks passed; it does not imply independent lake closure or global seam correctness.

## Sampling

`sampleElevation` returns both original and conditioned values from the nearest owned L1 cell, plus the exact queried position and source region. No interpolation is performed across cell or region boundaries. Consumers can inspect adaptive routing data only through the lower-level regional snapshot API at this experimental stage; the contract does not flatten that representation into a false high-resolution elevation field.

## Water

Physical regional ports expose canonical crossing IDs and their original crossing coordinates. IDs include the source transfer/crossing identity and do not depend on chunk order. A matching crossing does not certify its physical route. Lake IDs are discoverable, but lake shoreline and bathymetry remain unsupported for gameplay. Lake footprint geometry is not promoted to a qualified chunk surface.
