# Stage contracts

- `RegionalBoundaryPreparation.prepare(partition, bounds, width, height, cellSizeM, precomputedContracts?)` returns selected region contract, ports, transfer lists, crossing→child and transfer→child assignments, transit segments/destinations, and transit ports. Canonical crossing sequence IDs and endpoint order are unchanged.
- `RegionalSourceAllocation.allocate(RegionalSourceAllocationInput)` receives owned inventory, ownership, region, parent→child target array, child ownership grouping, and immutable `RegionalSourceGrid`. It returns precipitation, loss and runoff arrays plus parent source provenance and per-parent allocated terms.
- `RegionalWaterAccounting.evaluate(RegionalWaterAccountingInput)` reads the source arrays, physical inventory and ownership, boundary/transit ports, drainage accumulation, routed total and lake terms. It returns the existing ledger fields and residual in the same arithmetic order.
- `RegionalQualification.evaluate(RegionalQualificationEvidence)` preserves inclusive `<= 1.0` thresholds and historical precedence: routing conflict, drainage failure, footprint restriction, shoreline restriction, physical port restriction, then unsatisfied constraints.
- `RegionalLakeGraphAssembly.assemble(...)` consumes resolved drainage and already determined lake/port edges. It does not derive source, route, or shoreline values.
- `RegionalSnapshotAssembler.assemble(core, flows, adaptive, lakes)` maps grouped generated values into the unchanged `RegionalTerrainResult` contract without computing physical fields.

All `regionalstage` classes compile in `core` and do not reference rendering, platform, or research packages. Input records are stage-specific, not a shared generation context.
