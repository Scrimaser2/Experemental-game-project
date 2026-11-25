# Phase 3A.3 — Lake Contract Progress

## Implemented

`RegionalLakeContract` is an immutable regional view of a global logical lake. It references the authoritative lake ID and surface, parent-cell flooded fractions and physical intersection, parent ownership, local lake precipitation and losses, graph inflow/outflow edges, spillway cells, terminal state, and upstream/downstream lake IDs. `RegionalHydrologyContract.regionalLakes` carries these views; construction derives them from the existing effective graph and physical inventory and does not solve lake levels or discharge again.

Fractional footprint values are checked to be finite and in `[0, 1]`. The physical footprint must include all cells with a flooded fraction. The new focused fixture checks preservation of a fractional shoreline cell and rejection of invalid fractions.

The authoritative sources remain `EffectiveHydrologyGraphV1` (logical node, equilibrium level, graph edges, spillway, terminal status) and `PhysicalCellInventory` (regional cell ownership and lake-specific physical budgets). A region's contract is a view of those canonical values; it is not a separate lake model.

## Qualification status

This is a contract foundation only. It does **not** qualify Phase 3A.3 or any lake-bearing regional generation. `RegionalTerrainGenerator` still explicitly rejects lake-owned physical inventories and parent routes entering a lake. This is intentional until lake-aware source allocation, explicit logical lake routing, shoreline geometry, spillway routing, stitched conservation, and lake elevation continuity are implemented together. The eight unsupported rows and two lake-touching elevation checks therefore remain unresolved, and no 40-row PASS is claimed.

The required extended replay, synthetic fixture matrix, machine-readable lake artifacts, stitched geometry, full regression suite, determinism replay, and performance comparison have not been run. Gradle compilation could not start in the isolated environment: the normal Gradle cache was outside writable locations, while a temporary cache could not download the wrapper because external network access is unavailable.

Production terrain generation remains unchanged. A complete Phase 3A.3 implementation must continue from this contract foundation and meet the original Phase 3A.3 acceptance gates without treating contract construction as qualification.
