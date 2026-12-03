# Phase 3B.4a.1 pre-refactoring baseline

## Revision and environment

- Source revision: `89e7e331c189f3093d921a32545540a62130be00`.
- Working tree before measurements: clean.
- Hardware: MacBook Pro (`Darwin MacBook-Pro.local`, kernel 25.3.0), 8 logical processors; `hw.model` was unavailable in the restricted environment.
- Gradle daemon and benchmark JVM: OpenJDK 21.0.6, x86_64, maximum heap 2 GiB.
- Normal functional test JVM: OpenJDK 21.0.6, maximum heap 512 MiB.
- Gradle: 9.5.1.
- Repository baseline dependencies: `core` has no project dependencies; `rendering -> core`; `research -> core, rendering`; `lwjgl3 -> core, rendering`; `android -> rendering` (and transitively core).

## Quality gates

Commands:

```text
gradle architectureCheck
gradle test --no-parallel --max-workers=1 --rerun-tasks
gradle check --no-parallel --max-workers=1
```

The first combined `architectureCheck test` attempt failed at Gradle result finalization with `NoSuchFileException` for `core/build/test-results/test/binary/in-progress-results-generic.bin`; rerunning tests without parallelism succeeded. `architectureCheck` passed ARCH-002/016, ARCH-019, and ARCH-022. Its own output explicitly says ARCH-001..015, ARCH-017..018, ARCH-020..021, and ARCH-023..025 are only covered by contracts/tests/docs with coverage limits.

The successful normal tests report 199 tests: core 191, rendering 7, lwjgl3 1; zero failures, errors, or skips. Full `check` also passed, including 70 core research tests; zero failures, errors, or skips. Android lint completed and wrote `android/build/reports/lint-results-debug.html`.

## Runtime and allocation baseline

Bounded existing runner:

```text
gradle :core:terrainPhase3A4bRuntimeBenchmark -PresearchArgs='research/build/artifacts/phase3b4a1-baseline 1' --no-parallel --max-workers=1
```

The runner used seeds 24301, 285101, and 229668; 16 km regional bounds; 250 m base cells; one warm-up and one measured sample per case/mode. Output is preserved in ignored `research/build/artifacts/phase3b4a1-baseline/`. These are single-sample observations, so no variability estimate is available.

| Workload | Median ms | Thread allocated bytes | Notes |
|---|---:|---:|---|
| World initialization (seed 24301) | 419.212 | not captured per stage | Other seed runs: 64.885 ms and 131.906 ms |
| World initialization (seed 285101) | 64.885 | not captured per stage | |
| World initialization (seed 229668) | 131.906 | not captured per stage | |
| Regional generation, uncached | 231.444–628.055 | 558,495,848–571,445,768 | Across five cases; one sample each |
| Regional generation, shared contracts | 182.766–416.744 | 487,726,360–545,769,752 | Same inputs; fingerprints equivalent |
| Warm cached provider access | 0.314 | 5,672 | One sample |
| Adjacent provider generation | 185.933 | 539,599,688 | One sample |

The same successful `check` run emitted additional existing workload measurements:

- Chunk materialization (seed 24301, chunk 640,1216, 250 m sample spacing): 3,073.794 ms; heap-used delta -15,405,208 bytes (coarse GC-sensitive snapshot). This test also exercises spacing 250/25/5/1 m; one measured generation per spacing was 2,155–2,618 ms and thread allocation 4,665,568,384–4,676,816,080 bytes. These figures are dominated by the provider's cold dependency generation and are not isolated chunk-only cost.
- Streaming (seed 24301): scheduler call 7.132 ms, background materialization 698.424 ms, update-loop median 0.000583 ms, maximum 15.051 ms; retained snapshot estimate 7,712 bytes. These are one integration fixture run, not a distribution.
- Mesh build and per-call terrain sampling do not have a recorded timing/allocation baseline. Existing rendering tests use a synthetic 11x11 surface but record no timing. No desktop graphical acceptance was performed.

## Baseline limitations

The measured regional workload is meaningful for before/after comparison but uses one sample per case and mode. Retained memory is represented by sampled live heap/RSS rather than a retained-object graph. Existing chunk and streaming test output is recorded as-is and includes cold dependency generation. Mesh and isolated terrain sampling measurements are not available; no value is inferred or fabricated. Production implementation has not been changed before this baseline was recorded.

## Source hotspot inventory at baseline

| File | Lines | Initial responsibility audit |
|---|---:|---|
| `core/src/main/kotlin/com/dungeonMaster/geography/RegionalTerrainGenerator.kt` | 2611 | One object coordinates routing, terrain conditioning, lake support, shoreline and accounting; verify extraction seams and behavior risk |
| `core/src/main/kotlin/com/dungeonMaster/geography/ConservativeRegionPartitioner.kt` | 753 | Physical inventory, ownership partitioning and invariant validation |
| `core/src/main/kotlin/com/dungeonMaster/geography/EffectiveHydrology.kt` | 700 | Graph model, construction/validation and traversal concerns |
| `core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeShoreline.kt` | 591 | Shoreline footprint, bathymetry and geometry responsibilities |
| `core/src/main/kotlin/com/dungeonMaster/spatial/SpatialTerrainContract.kt` | 581 | L1 contracts, chunk identity/materialization and source anchor construction |
| `core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt` | 495 | Hydrology resolution stages and numerical contracts |
| `lwjgl3/src/main/kotlin/com/dungeonMaster/lwjgl3/TerrainViewerLauncher.kt` | 477 | Bootstrap, camera/input, streaming, mesh work, GPU resources, drawing, overlays, telemetry and disposal are combined |
| `core/src/main/kotlin/com/dungeonMaster/geography/AdaptiveRegionalRefinement.kt` | 468 | Refinement selection, routing and geometry/data assembly |
| `core/src/main/kotlin/com/dungeonMaster/runtime/streaming/ChunkStreaming.kt` | 398 | Interest reconciliation, queue policy, worker lifecycle, completion publication, cache and telemetry |
| `core/src/main/kotlin/com/dungeonMaster/terrain/GameplayTerrainSurface.kt` | 283 | Sampling, interpolation, derivative/normal and classification contracts |
| `research/src/main/kotlin/com/dungeonMaster/TerrainAtlasGenerator.kt` | 620 | Asset generation and file/render orchestration; research-only |

This inventory identifies inspection targets, not proof by line count. Detailed responsibility and mutability findings will be completed as each component is inspected.
