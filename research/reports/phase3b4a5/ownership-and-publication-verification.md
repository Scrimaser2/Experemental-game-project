# Ownership and publication verification (GH25, RP24, RD22)

Residual verification closure identified by the Phase 3B.4a.4.2.1 independent audit. These are
evidence gaps, not established production defects. No production source was changed for this
checkpoint.

## GH25 - retained global publication inventory

`core/src/test/kotlin/com/dungeonMaster/terrainresearch/GlobalHydrologyRetainedContractTest.kt`

Published-state inventory covered by the complete fingerprint:

| Object | Fields |
|---|---|
| `ConservativeHydrologyResultV1` | `lakes` (all 12 `ConservativeLakeSolution` fields incl. sorted `floodedFractions`), `lakeOwnerByCell`, `lakeInputs` (all `ConservativeLakeInput` fields and every `LakeCellTerms` field), `cascadeNodes` (id, downstream, outlet, spill, full input), `terminalDischargeM3PerYear`, `routingReceivers`, `conditionedSurface` |
| `EffectiveHydrologyGraphV1` | `nodes`, `edges` (all 14 fields incl. path, coordinates, lake semantics, catchment, spatial status), `sources`, `losses`, sorted `terminals`, `lakeEquilibria` (all fields), `routingReceivers`, `floodedLakeByCell`, `conditionedElevationByCell`, `spillwayByLakeNode`, `lakeOwnershipByCell` |

Ownership classification:

| Kind | Examples |
|---|---|
| Immutable scalars / value objects | solution scalars, node/edge/source/loss records |
| Defensive copy | `conditionedSurface` is `legacy.filledHeight.copyOf()`; asserted not to alias world state |
| Transferred owned buffer | `routingReceivers` (prepared basin-routing array, not the legacy `downstream`) |
| Published copies | graph receiver/conditioned lists are rebuilt from the conservative arrays; asserted unaffected by later mutation of those arrays |
| Read-only-interface collections | graph lists/maps are copies; mutable backing storage remains only in the two result arrays, whose consumer contract is read-only |

Retained-instance execution: world A objects are retained, world B (seed 285101) is generated and
solved, graph B and partition B are built, a contract is materialized, and a representative region
is generated through `RegionalTerrainGenerator`. World A fingerprints are then re-observed. The test
also asserts A and B differ meaningfully (global and partition fingerprints).

## RP24 - partition and contract retention

`RegionalPartitionContractTest.retained partition contracts survive rematerialization shared generation and a second partition`

- Retains contracts for every region of partition A (seed 24301, 64² world).
- Rematerializes all contracts in reverse order and asserts equal canonical fingerprints while
  asserting the instances differ (rematerialization is not retention).
- Generates a representative region with retained shared `RegionalSpatialFlowContract` instances.
- Builds independent partition B (seed 285101) and materializes all its contracts.
- Re-observes partition A contracts and shared contracts: unchanged.
- Contract fingerprint covers: region, seed, version, graph identity, physical boundary
  constraints, mandatory rivers, lake membership and surfaces, accounting transfers, parent cell
  ids and ownership, original/conditioned elevations, internal topology, destinations, physical
  terms, spillway geometry, lake contracts, lake destinations and refined footprints.

## RD22 - publication ownership

Extended `RegionalDrainageContractTest`:

- Partial-failure result (`UNSATISFIED_CONSTRAINTS`) retains downstream, conditioned elevation,
  accumulation, node residuals, regional residual, maximum conditioning, terminal cells, message
  and full fingerprint after later requests and caller-buffer mutation.

Extended `RegionalOrchestrationEvidenceContractTest`:

- `RegionalSharedBoundaryConditioning.apply` does not mutate an earlier published drainage profile,
  its downstream array, or the caller-supplied elevation profile.

Caller-mutation isolation for the successful publication was already covered and remains.

## Limitations

- These tests prove publication stability of the listed fields. They do not prove deep
  immutability of every nested collection in every API; the contract for the two primitive arrays
  remains a read-only consumer contract.
- Retained verification runs on the established 175²/64² fixtures with the established default
  configuration, not every world size.
