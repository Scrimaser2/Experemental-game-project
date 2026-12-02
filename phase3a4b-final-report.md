# Phase 3A.4b — Runtime and Compact Research Exports

## Verdict

**Bounded implementation complete; Phase 3A.4a remains `PHASE_3A4A_PARTIALLY_QUALIFIED`.** Production world-generation defaults and gameplay behavior are unchanged. The new provider is an experimental L1 entry point for future L2 work; it does not qualify lake beds, shorelines, or regional cases that remain unsupported.

Base source revision: `19e6695` (`chore: compact terrain research pilot artifacts`). Earlier references: Phase 3A.3 `ed0cda2`; 3A.4a implementation `e781bbc`; 3A.4a finalization `08b9694`. Implementation commit: `763a969b9ecda323a2ae05ddace61fae057a5ac2` on branch `codex/phase3a4b`.

## Runtime architecture

See [phase3a4b-runtime-architecture.md](phase3a4b-runtime-architecture.md) for the execution diagram and provider contract.

`CachedRegionalTerrainProvider` builds one canonical world context per provider instance, indexes its authoritative graph and partition once, precomputes spatial contracts and graph identity, then serves stable `RegionId` requests through a bounded LRU (default capacity 8). Cache identity includes seed, map size, hydrology config, region size, cell size, regional config, algorithm version, authoritative graph identity, and region coordinates. Requests are serialized; `getRegionAsync` is an asynchronous-compatible boundary and does not enable parallel region generation. Returned snapshots copy mutable arrays and nested collections before exposing a result copy. Qualification status and regional measurement scope remain explicit.

## Performance baseline and measured change

Benchmark command:

```sh
./gradlew :core:terrainPhase3A4bRuntimeBenchmark
```

Configuration: canonical 175-cell world, 16 × 16 km regions, 250 m base cells, existing detail amplitudes, one warm-up and three timed samples per case/mode. Runtime: OpenJDK 21.0.6 x86_64, macOS 26.3.1, 8 available processors, 2 GiB max heap. P95 uses nearest-rank `ceil(p*n)`; with three samples P95 is the sample maximum. Allocation is per-thread JVM allocation; RSS is sampled with `ps`; heap is the maximum before/after live-heap sample, not the JVM peak counter.

| Case | Status | Uncached median | Shared-contract median | Change | Allocation change |
|---|---|---:|---:|---:|---:|
| Qualified lake-free, seed 24301 region (10,19) | PASS | 302.436 ms | 225.753 ms | −25.4% | −5.6% |
| Spatial transit, seed 285101 region (11,16) | PASS | 224.625 ms | 181.853 ms | −19.0% | −2.5% |
| Adaptive routing, seed 285101 region (12,16) | PASS | 207.120 ms | 181.379 ms | −12.4% | −2.5% |
| Lake-bearing scoped balance, seed 24301 lake 46 region (9,14) | PASS | 382.388 ms | 254.307 ms | −33.5% | −5.5% |
| Known unsatisfied, seed 229668 region (13,18) | UNSATISFIED_CONSTRAINTS | 612.105 ms | 459.105 ms | −25.0% | −12.0% |

Across the five case medians, the median reduction is **25.0%**; the 30% target was not reached. The unsatisfied case remained `UNSATISFIED_CONSTRAINTS`; no status or physical tolerance was relaxed. Every pair of paths had matching full-state fingerprints.

Cached provider access median was **0.021 ms**. The bounded provider run recorded 5 requests, 3 hits, 2 misses, 2 generated regions, and 0 evictions at capacity 8. The neighboring region request took 197.422 ms. No lake research dependency closure was generated.

Setup medians across the three seed contexts were: conservative hydrology 6.768 s, partition 342.811 ms, and graph plus source inventory 308.807 ms. Within regional generation, median stage timings for shared contracts were 9.031 ms for base drainage and conditioning, 8.693 ms for route embedding, and 5.571 ms for runtime validation. Lake-bearing cases have additional work: shoreline and bathymetry measured 30.045 ms for the lake 46 case and 85.617 ms for the known unsatisfied case.

The 4× lake overlay is now allocated and sampled only when local positive-area lake footprints exist. The lake-free benchmark asserts that footprint and shoreline maps stay empty. The overlay timer was 0.002 ms for the lake-free case; lake-bearing cases retained the existing overlay and geometry calculations. This removes unused fine-grid work without changing lake selection or qualification. Sampled live heap and RSS varied across repetitions, so no peak-memory reduction claim is made.

Detailed samples and stage measurements are in `core/build/terrain-research/phase3a4b-runtime/` (copied into the portable review archive). Historical 3A.4a measurements are not compared as equivalent runtime baselines.

## Exports and storage

`ResearchArtifactWriter` defaults to SUMMARY. It streams gzip evidence, counts every offered measurement and violation, bounds failure samples, and records persisted/truncated counts. DIAGNOSTIC keeps selected keys plus failures under a configurable 100 MiB default evidence budget. FULL is opt-in and requires an explicit byte budget. The focused run used SUMMARY: 34 rows evaluated, 6 unsupported/unsatisfied observations retained, 0 truncated, 407 compressed evidence bytes. Its complete output directory was far below 5 MiB. Output setup enforces at least 15 GiB free space.

The new export-mode tests execute the same verdict/fingerprint path under SUMMARY, DIAGNOSTIC, and FULL and verify that storage filtering does not affect validation. The historical full research export path remains available.

## Verification

- Targeted provider/cache and export tests: **5/5 PASS**.
- Full `:core:test`: **223/223 PASS**, 0 failures, 0 errors, 0 skipped.
- Runtime benchmark: 5 cases, 3 measured samples per mode, 1 warm-up; fingerprints matched and the unsupported case stayed unsatisfied.
- `git diff --check`: PASS.
- No full 14-transfer replay, broad seed campaign, maps, or per-cell exports were run.

## Remaining limits and next phase

The inherited Phase 3A.4a blockers remain: incomplete independent lake balances and cascade measurements, unqualified shoreline geometry/seams, incompatible shared shoreline intervals, and terrain displacement over the unchanged 100 m limit (maximum 203.621 m). The known lake-bed, shoreline, and regional failures remain explicit; production behavior is unchanged.

Proceed to **Phase 3A.4d — L1 Output Contract and Experimental L2 Integration**. L2 consumers must check the returned status and measurement scope, reject unsupported geometry for gameplay use, and keep the provider cache bounded. Broader asynchronous or parallel generation should wait for an actual L2 concurrency requirement.
