# Regional generator pipeline

## Observed order before extraction

`RegionalTerrainGenerator.generate` validates region geometry and dimensions; samples parent/refined elevation; projects spatial transfer contracts and assigns canonical crossing/child ownership; allocates physical source/runoff arrays and maps parent cells to children; resolves local drainage destinations and mandatory boundary routes; constructs and routes adaptive connectors/refinement; builds regional drainage and conditioned elevation; calculates expected/actual port flows and terminal destinations; performs lake membership, footprint, shoreline, spillway/cascade and regional lake graph work; builds physical water ledger and discrepancy terms; validates routing, topology, lake geometry, and physical constraints; then assembles `RegionalTerrainResult`.

The observed implementation is still a single `generate` method of roughly 2,250 lines inside a roughly 2,600-line source file (before extraction; source length alone is not an acceptance criterion). Many local functions close over the method's arrays/maps, so moving the entire body behind a shared context would not establish meaningful isolation.

## Current stage graph

```mermaid
flowchart TD
  request[World + bounds + graph + partition + inventory] --> elevation[RegionalElevationFieldBuilder]
  request --> ports[Transfer projection and canonical port ownership]
  request --> runoff[Physical source and local runoff allocation]
  elevation --> routing[Boundary, drainage and adaptive route resolution]
  ports --> routing
  runoff --> routing
  routing --> terrain[Drainage and conditioning]
  terrain --> lakes[Lake footprint, shoreline and lake graph]
  runoff --> accounting[Water ledger and boundary discrepancies]
  ports --> accounting
  terrain --> accounting
  lakes --> validation[Physical and topology validation]
  accounting --> validation
  validation --> result[RegionalTerrainResult assembly]
```

Only the elevation node is currently an extracted production stage. Other nodes document observed responsibilities, not completed extractions. The exact call ordering is interleaved in the original method; this diagram groups data dependencies and does not authorize reordering.
