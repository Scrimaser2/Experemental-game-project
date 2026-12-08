# Responsibility decomposition

| Stage | Responsibility moved | Input → output | Owner / mutation boundary |
|---|---|---|---|
| `RegionalBoundaryPreparation` | Spatial contract lookup/projection, endpoint selection, canonical crossing child assignment, transit destinations | partition + region grid → `RegionalPreparedBoundary` | Owns mutable crossing and transfer-cell maps for the current generation. |
| `RegionalSourceAllocation` | Parent physical term split, overlap weighting, source distribution and provenance | explicit source request + immutable grid geometry → owned source arrays/maps | Allocator creates arrays; generator holds them through snapshot publication. |
| `RegionalWaterAccounting` | Land/lake budgets, physical/transit flux, terminal discharge, residual | routing outputs + input inventories → `RegionalResolvedWaterLedger` | Read-only inputs; new value object output. |
| `RegionalQualification` | Existing ≤1 m³/year balance rules and status precedence | scalar physical evidence → decision | Stateless. |
| `RegionalLakeGraphAssembly` | Resolved land, shoreline, spillway, cascade, port graph edges | resolved drainage and typed edges → graph | New graph collections; no hydrology recalculation. |
| `RegionalSnapshotAssembler` | Existing public result construction | core, flow, adaptive, lake output records → `RegionalTerrainResult` | Transfers owned primitive arrays per previous behavior; route arrays are copied by caller. |

Boundary, source, accounting, qualification and assembly are independently exercised by focused stage tests. Existing spatial projector tests and real lake/transit regional tests cover boundary and graph-related invariants. See `tests/` in the archive.
