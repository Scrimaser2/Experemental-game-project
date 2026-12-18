# Replay state ownership

## Lifetimes

| Lifetime | State | Owner after decomposition |
|---|---|---|
| Process | Output directory, gzip flag, selected corpus, 47 artifact sinks, checkpoint accumulator | `ReplayOptions`, `ReplayArtifacts` |
| Process/session | Source revision and dirty-worktree fingerprint | `ReplayProvenance` (immutable) |
| Seed | `GeneratedWorld`, `HydrologyConfig`, `EffectiveHydrologyGraphV1`, `RegionalPartitionResult`, physical inventory | `ReplaySeedContext` (immutable); built by `ReplaySeedRun` |
| Transfer | Projection, projection hash, original regions, parent-route lake destinations, crossing ports | `ReplayTransferRun` (set once in `prepare`) |
| Transfer | Lake ids touching the transfer, fragment owners, outlet regions, visited/spillway path lakes, reconstructed imports/cascades, support regions and the three orders | `ReplayLakeGraphScope` (immutable after construction, except the internal fragment map that is extended before any consumer) |
| Transfer | Constraint map, final results, three fingerprint maps, reproducibility flag, generation instance count | `ReplayGenerationOutcome` (immutable) |
| Transfer | Lake scope cache and lake measurement cache, in-progress recursion set | `ReplayLakeMeasurement` |
| Lake | Cached `LakeScope` / `LakeMeasurement`, exported measurement keys | `ReplayLakeMeasurement`, `ReplayArtifacts.lakeMeasurementExported` |
| Transfer | Contract export terms and spillway flags | Locals inside `ReplayLakeContractExports` / `ReplayLakeSpillwayExports` |

## Invariants

- Nothing from a transfer is hoisted to seed or process lifetime. The AUD-54-01 regression in
  this family came from exactly such a hoist; per-seed/per-transfer construction is preserved.
- Generation caches are per transfer (`generationCountByRegion`), and every generated region
  instance is recorded in `phase-performance.csv` exactly as before.
- The lake scope cache is keyed by lake id within one transfer, matching the original local map.
- The in-progress set preserves the original recursion cycle guard: a cycle returns an uncached
  incomplete measurement without removing the marker.
- `ReplayLakeMeasurement` receives the final `results` map, which is never mutated after
  `generateInOrder(normalOrder, constraintMap)`.
- Artifact sinks are the single publication owner; stages append only.
- `qualification-checkpoints.csv` is replaced atomically per transfer.

## Mutable state that intentionally remains

- `ReplayArtifacts` accumulators and streamed CSV writers (process lifetime).
- `ReplayLakeGraphScope` discovery sets during construction (`outletRegions`, `visitedLakeIds`,
  fragment map) - all finalized before exports begin.
- `ReplayLakeMeasurement` caches.
