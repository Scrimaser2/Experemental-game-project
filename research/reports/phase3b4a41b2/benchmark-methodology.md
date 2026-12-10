# Benchmark methodology

## Scope and measurement boundary

The common harness operates on the established five-case regional corpus and the `uncached` and `shared-contracts` modes. World creation, conservative hydrology initialization, partition construction and contract setup occur before the timed regional-generation action. The timed interval brackets `RegionalTerrainGenerator.generate`; thread allocation is measured adjacent to its wall-clock boundaries. Fingerprint generation and repeatability validation happen after timing, and are included in warm-up so their JIT compilation is exercised before measured samples. CSV serialization and the research export are outside the timed interval.

The exact measured harness is `benchmark/Phase3A4bRuntimeBenchmark.kt`, SHA-256 `f4e7943a8b1dcd0542fdbcea222705296be61fc9c5fceaf0d9d95dac7d36d213`. All successful runs record this hash.

## Execution plan

- Stage 1: three independent native C processes for RG03, RG05 and RG01, both modes, ten warmups and ten measurements.
- Stage 2: six counterbalanced A/B/C priority blocks in fixed order `ABC`, `BCA`, `CAB`, `ACB`, `CBA`, `BAC` for RG03, RG05 and RG01.
- Stage 3: three further matched full-corpus blocks in `ACB`, `CBA`, `BAC` order across RG01–RG05.
- Each process uses ten warmups and ten measured calls per case/mode. No benchmark JVMs overlapped.
- One translated C-only diagnostic and two permitted JFR diagnostic processes were kept separate from primary comparisons.

## Metrics and statistics

Primary metrics are per-process medians of wall milliseconds, generation-thread CPU milliseconds and thread-allocated bytes. Process CPU, GC counters/notifications, JIT compilation-time deltas, heap, RSS and timestamps are diagnostic evidence. GC counters and overlapping notification durations are reported separately and are not assumed to be exact stop-the-world accounting.

Each comparison uses paired per-block medians. Directions are `B/A`, `C/B` and `C/A`; ratios above one mean greater time or allocation. The independent unit is a matched process block, not repeated calls inside one JVM. The report gives median matched ratios, all block ratios, and percentile bootstrap 95% intervals over matched block ratios (20,000 draws; fixed random seed `0x341B2`; linear interpolation). With only three full-corpus blocks, the interval is necessarily coarse.

A diagnostic outlier rule flags a sample if its wall time is at least 1.5 times its process/case/mode sample median, or if wall minus generation-thread CPU is at least 20 ms while their ratio is at least 1.15. Flags prompt investigation only; no flagged sample is removed from analysis.
