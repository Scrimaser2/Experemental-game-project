# Performance comparison

## Method

The focused runner was executed twice on baseline `d2d43a809760b3202f8097cddaf4ed2fca02d640` and twice on the lifecycle-final tree, yielding 30 baseline and 30 earlier-final CPU samples per paired metric. After the allocation fix, it was run three more times on the same host and JVM, yielding 45 post-fix final samples across three sessions. Each session used 10 warmups and 15 measured samples. The workload uses a procedural 250 m chunk at 5 m spacing (51 × 51 vertices), with batches of ten mesh builds. All runs used Java 21.0.6 OpenJDK 64-Bit Server VM and the same host/configuration. The host reports arm64 while the JVM reports `Mac OS X x86_64`; core count and RAM were unavailable.

A follow-up isolates the production `TerrainGpuResourceManager` admission path with a fake handle and no GL context. The same 256 preallocated request keys and harness were run for 15 samples on pre-fix lifecycle commit `36aada1d9e4aeb7208ab5ba68d1c863cec220590` and the final implementation. Both runs used 128 handles and 64 MiB estimated-byte limits, with high-water 127 resident + 1 reserved and 15,825,408 estimated bytes (about 15.1 MiB). This is a focused comparison against the immediately preceding manager; the original pre-refactoring GPU admission was private to a GL-backed screen and cannot be measured headlessly. Bytes are estimates, not driver measurements.

## Paired CPU results

Values are median nanoseconds/op with median absolute deviation (MAD), followed by median allocated bytes/op. Allocation comes from `ThreadMXBean` on the calling thread; scheduler worker allocations are excluded.

| Metric | Baseline (30 samples) | Final after allocation fix (45 samples across 3 sessions) | Observation |
|---|---:|---:|---|
| Mesh NEAR | 1,696,466 (MAD 558,256); 3,249,814 B | 1,190,608 (MAD 116,642); 3,039,227 B | Allocation −6.5%; faster median |
| Mesh MEDIUM | 1,053,398 (MAD 50,412); 1,989,291 B | 1,032,854 (MAD 181,517); 1,946,019 B | Allocation −2.2%; timing within final dispersion |
| Mesh FAR | 886,304 (MAD 38,606); 1,656,371 B | 762,412 (MAD 31,062); 1,644,811 B | Allocation −0.7%; faster median |
| Surface query | 81,091 (MAD 4,206); 147,491 B | 73,849 (MAD 6,744); 133,123 B | Lower median time and allocation |
| Render coordination | 8,192 (MAD 2,198); 4,134 B | 5,322 (MAD 626); 4,134 B | Lower final median |
| Scheduler submit | 21,896 (MAD 6,354); 1,000 B | 17,333 (MAD 4,042); 1,000 B | Lower final median |
| Scheduler completion | 972,272 (MAD 61,874) | 1,023,792 (MAD 109,501) | Slightly higher median; ranges overlap within final variation |
| Scheduler reported queue wait | 46,271 (MAD 17,042) | 32,125 (MAD 8,417) | Worker-scheduling sensitive; lower final median |
| Scheduler mesh build | 922,354 (MAD 41,354) | 970,917 (MAD 113,459) | Slightly higher median; ranges overlap within final variation |
| GPU admission accounting (pre-fix vs final, 15 each) | 3,082 ns (MAD 114); 288 B/op | 3,119 ns (MAD 116); 288 B/op | +1.2% median time, within dispersion; same 127+1 count and 15,825,408 estimated-byte high-water |

The allocation follow-up removed one `IntArray` allocation per triangle while preserving the original vertex accumulation order. Three post-fix sessions (45 samples) show lower mesh allocation medians than baseline at all LODs (0.7–6.5% lower). NEAR and FAR timing medians are lower; MEDIUM timing is within its final dispersion. Scheduler completion and build medians are slightly higher, with overlapping median-absolute-deviation ranges. The latest isolated admission comparison measures 3,119 ns/op (MAD 116), 288 B/op vs. 3,082 ns/op (MAD 114), 288 B/op before the resource-lifecycle change. True GPU timing and total frame timing are not measured. Raw post-fix samples are in `metrics/phase3b4a2-renderer-after-normal-allocation-fix.csv`, `metrics/phase3b4a2-renderer-after-normal-allocation-fix-repeat.csv`, and `metrics/phase3b4a2-renderer-final-hardening.csv`; prior paired samples are preserved in `metrics/phase3b4a2-renderer-{baseline,final}.csv`.
