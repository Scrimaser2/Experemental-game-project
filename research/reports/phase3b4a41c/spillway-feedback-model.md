# Spillway feedback model

## Interleaved execution

1. `RegionalLakeSpillwayPreparation` imports externally reconstructed lake outflow before routing workspace construction. It sorts by lake ID, validates outlet ownership, skips lakes already represented by local terminal cells, then updates the existing imported volume, terminal membership, expected terminal volume, and lake attribution maps together.
2. `RegionalLakeCascadePreparation` indexes authoritative parent raster edges by canonical `raster:from:to` transfer ID. `RegionalLakeSpillwayPreparation` attributes eligible outgoing crossings after checking the existing 1 m³/year volume allowance.
3. Initial D8 drainage runs with the existing land imports.
4. `RegionalLakeSpillwayFeedback` measures each eligible local overflow from routed lake-terminal accumulation, local lake net terms, and lake accounting imports. It checks finite/nonnegative balance and the existing 1 m³/year match, then checks whether outlet-child sources have a compatible authoritative destination.
5. Accepted measured outflow mutates the shared routing `imported` map and lake outflow maps. A second drainage resolution runs only if at least one measured import was added and no conflict was recorded.
6. Existing bounded repair follows. Only after repair does `RegionalRoutingWorkspace.publish` transfer route-owned state to `RegionalRoutingResult`.

This preserves the feedback cycle instead of pretending the lake and routing stages form one linear pipeline.

## Failure and partial mutation

The feedback component preserves the original loop behavior: the lake terminal observation is added before the overflow balance is checked; an invalid lake records a conflict and returns from that lake's iteration; earlier accepted lake mutations remain in place; a later lake iteration may still run; and drainage recomputation is skipped if any conflict exists. No rollback is introduced.

The coupled mutable values are references owned by the active generation call. No routing workspace is moved into the lake component, and the final routing result still publishes after lake mutations and repair.

## Source-derived calculation

For each lake with one regional `LAKE_OVERFLOW` edge and a locally owned outlet:

`actualOutflow = routedInflow + localLakeNet + accountingIn`

The existing conflict path is retained for nonfinite outflow, outflow below `-1e-6`, a balance discrepancy greater than `1.0 m³/year`, or incompatible independently routed sources at the outlet child.

## Executable evidence

The focused orchestration tests directly check external import coupling, owner rejection/local skip, cascade crossing volume tolerance, valid measured overflow with a second drainage result containing the imported volume, and mismatch behavior that preserves the pre-balance terminal observation without importing the invalid volume. These are controlled synthetic tests, not a claim of broad physical lake conservation.
