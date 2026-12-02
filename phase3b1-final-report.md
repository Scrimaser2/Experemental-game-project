# Phase 3B.1 — Gameplay Chunk Materialization and Streaming Foundation

## Verdict

`PHASE_3B1_PARTIALLY_ACCEPTED`. The streaming subsystem and opt-in diagnostic are implemented. The final normal core suite passed **246/246**, and the desktop diagnostic compile passed. A real provider streaming fixture materialized one chunk from supported seed 24301 region (10,19) asynchronously. The live launcher started and ran without another exception before controlled shutdown; visual accessibility/screenshot verification was unavailable. Several requested movement and shutdown scenarios remain partial or unrun. This subsystem result does not change the inherited `PHASE_3A4A_PARTIALLY_QUALIFIED` or `PHASE_3A4D1_PARTIALLY_ACCEPTED` verdicts and does not qualify physical geography or claim a playable world.

## Implementation

- Reuses `ExperimentalChunkGenerator`, `L1SpatialContract`, `CachedRegionalTerrainProvider`, immutable chunk snapshots, content fingerprints, and existing source capability/suitability states.
- Added `ChunkStreamingManager` with multi-source spatial interest, square active/prefetch selection, active/priority/distance/aging/stable ordering, candidate and request limits, deduplication, a single provider-safe worker, bounded completion queue, request epochs, stale-result rejection, inactive LRU cache, memory estimates, backpressure, counters and controlled shutdown.
- L2 requests include provider world/config identifiers and an authoritative provider-context fingerprint, partition, chunk coordinate, sample spacing, contract/generation revisions and materialization profile. Physical spatial identity remains independent of sample spacing.
- `ExperimentalChunkGenerator` defaults to 25 m spacing and includes every L1 region intersecting the chunk footprint, even if a narrow edge region contains no sample point. Source features, capabilities and qualification compose across these dependency regions.
- Added `:lwjgl3:runStreamingDiagnostic` and `StreamingDiagnosticLauncher`; production `Main` and `Lwjgl3Launcher` are unchanged. The screen supports camera movement, zoom, test teleports, radius/prefetch settings, chunk and region boundaries, baseline elevation dots, crossing/lake markers, lifecycle colors and queue/cache statistics.
- A live launch exposed and fixed map mutation during LRU eviction and moved initial interest registration onto the LibGDX application thread.

## Lifecycle and threading

See [chunk-lifecycle.md](chunk-lifecycle.md), [spatial-interest-contract.md](spatial-interest-contract.md), [scheduler-design.md](scheduler-design.md), [cancellation-semantics.md](cancellation-semantics.md), [resource-budgets.md](resource-budgets.md), and [threading-model.md](threading-model.md). Generation runs on one worker. The update thread publishes immutable completions within configured count/time limits and never waits on generation. Running source work is not force-cancelled; obsolete epochs are discarded. `activeChunks()` only exposes baseline-suitable snapshots; restricted diagnostic data remains separately marked.

## Defaults

25 m sampling; 250 m chunks; active radius 2; prefetch radius 3; 1 worker / in-flight; completion queue 1; queue 128; active/prefetch candidates 64 each; interest sources 16; radius cap 8; L2 inactive cache 128 entries; estimated retained-snapshot budget 128 MiB; completion processing 4 results / 2 ms. The estimator is not JVM heap or RSS.

## Preflight

Case C: `ACCEPTED_EXPERIMENTAL_LIMITATION`. Research and runtime use the same default hydrology/regional configuration, but historical selected-transfer replay builds support regions, lake cascade imports and measured boundary constraints. The bounded runtime provider does not recreate that dependency closure. It supplied zero adaptive nodes/routes to the adapter; an adapter-only correction cannot recover absent observations. No data was fabricated.

Case D: `BLOCKED`. Existing seed 24301 regions (10,19)/(11,19) share canonical boundary coordinates and samples, but region (11,19) is `UNSATISFIED_CONSTRAINTS`, there are no common crossing IDs and no independent source seam qualification. Current compact evidence does not establish a replacement supported pair for this bounded check. No historical terrain/lake correction or seam smoothing was attempted. Full reasoning is in [source-limitations.md](source-limitations.md).

## Verification and measurements

The full core suite passed **246/246**. Desktop compilation passed. The focused real integration materialized one 250 m chunk at 25 m sample spacing from region (10,19): interest scheduling 12.624 ms, queue wait 5.311 ms, chunk materialization 739.325 ms, end-to-end to coordinator publication 744.636 ms. It completed with source `PASS`, one L1 miss and one L1 hit. One measurement is not a throughput guarantee and is not sufficient for median/P95 statistics.

The 11×11 snapshot has 1,936 bytes of primitive elevation arrays and a 7,264-byte complete-snapshot estimate. Live heap and process RSS were not measured. The integration fixture settled one chunk with radius zero; it did not measure the full 25-chunk default active footprint. The diagnostic process ran after the concurrency fix without another exception, but visual inspection and screenshot capture were unavailable.

See [phase3b1-acceptance-matrix.md](phase3b1-acceptance-matrix.md), `metrics/streaming-scenarios.csv`, `metrics/chunk-lifecycle.csv`, `metrics/queue-statistics.csv`, `metrics/phase3b1-cache-statistics.csv`, `metrics/memory.csv`, `metrics/cancellation.csv`, `metrics/deduplication.csv`, `metrics/phase3b1-determinism.csv`, and `metrics/phase3b1-performance.csv`.

## Reproduction and follow-up

Commands: [phase3b1-reproduction.md](phase3b1-reproduction.md). The portable review ZIP and three standalone review documents are delivered under `~/Desktop/rpg_dev/`. Recommended next phase: [phase3b1-next-phase-recommendations.md](phase3b1-next-phase-recommendations.md), Phase 3B.2 terrain visualization and render LOD, after completing the real-provider movement, teleport, restricted-source and shutdown scenarios.
