# Ownership and publication verification (GH25 / RP24 / RD22)

All tests below pass in the final unfiltered suite (432 tests, 0 failures).
No production behavior was changed by these repairs.

## GH25 — `GlobalHydrologyRetainedContractTest`

Retained (never recomputed at assertion time): world A, conservative result A,
effective graph A, physical inventory A, partition A, contract A, plus the audit
result objects produced before any world-B work:
`EffectiveHydrologyValidator.validate(graphA)`,
`validateSpatialPaths(graphA, worldA)` and
`validateAgainstWorld(graphA, worldA)`.

- `globalFingerprint` (pre-existing, retained): every published field of
  `ConservativeHydrologyResultV1` and `EffectiveHydrologyGraphV1` (lakes, lake
  inputs, cascade nodes, owners, routing receivers, conditioned surface, nodes,
  edges with raw volume bits and parent raster paths, sources, losses, terminals,
  equilibria, flooded/ownership maps, spillways).
- New `inventoryFingerprint(inventoryA)`: all 15 `PhysicalCellInventory` fields
  per cell with raw Double bits.
- New `auditFingerprint(...)`: audit validity/issues, every
  `EffectiveWaterBalance` field with raw bits, and all `SpatialPathAudit` fields
  (validity, issues, unsupported edges, uphill counts, max deltas bits,
  tolerance violations) for both independent audits.
- New `worldFingerprint(worldA)`: size, downstream receivers, filled heights.
- `RegionalPhysicalInventoryValidation.validate(...)` returns `Unit` — it
  publishes no object, so it is exercised before the later operations and
  documented in-test as not retainable (repeat validation is a separate property,
  also covered by the physical-inventory test).

After generating world B (seed 285101), its graph/inventory/partition/contract
and a representative region, the retained A instances are re-fingerprinted and
must be identical; B fingerprints/audits must differ (world B and its generation
both proven to execute). Caller-mutation isolation of published buffers remains
the separate pre-existing test (no deep-immutability claim, no defensive copies
added).

## RP24 — `RegionalPartitionContractTest` (retained contracts test)

Fixes applied to the previously identified gaps:

- The final assertion now reads the **retained** canonical map:
  `assertEquals(canonicalFingerprints, canonical.mapValues { contractFingerprint(it.value) })`.
  Rematerialization equality (`materializeAll(regionsA)`) is kept as a separate
  assertion.
- One retained shared-contract map (`val retainedShared =
  SpatialTransferProjector.project(partitionA)`) is fingerprinted, passed as
  `precomputedSpatialContracts = retainedShared` into regional generation, and
  re-fingerprinted afterwards; reprojection equality is asserted separately.
- New `partitionInventoryFingerprint(partitionA)` on the retained partition
  object: seed, canonical hash, partition millis (bits), ownership raster size,
  per-cell ownership, all bounds (id + min/max bits), every physical transfer
  (id, from/to cells and regions, volume bits, crossing X/Y bits, intermediate
  regions, and every crossing's geometry/regions), lake accounting transfers
  (all fields), complete ledgers including lake accounting in/out (bits),
  lake-region residuals (bits), and mandatory river transfer identities.
- Reverse-order rematerialization on distinct instances, independent partition B
  (seed 285101, size 64) execution, and non-equal canonical hash are retained
  from the previous phase; the fixture retains ≥2 regions (asserted).
  Successful/restricted region status expectations remain source-derived
  (`generated.region == bounds.id`).

## RD22 — `RegionalDrainageContractTest` (preserved, narrowly extended)

Pre-existing evidence retained verbatim: partial-failure publication retaining
diagnostics arrays/residuals after subsequent requests and caller-buffer
mutation, successful-publication isolation, and shared-boundary conditioning
isolation in `RegionalOrchestrationEvidenceContractTest`. The partial-failure
test's fingerprint already covered every `RegionalDrainageResult` field
(status, downstream, conditioned elevation, accumulation, terminals, rivers,
maximum conditioning, node/regional residuals, message, conditioning mode,
fill/breach maxima with bits). Added only the demonstrably missing explicit
re-reads after mutation/subsequent requests: retained `status` and non-blank
`message` re-asserted, `terminalCells == {2}` re-asserted, and `riverCells`
captured before and asserted equal after. No production change; no drainage
matrix reopened.
