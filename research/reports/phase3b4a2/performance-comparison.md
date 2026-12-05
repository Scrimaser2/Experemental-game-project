# Performance comparison

## Method

The focused runner was executed twice on baseline `d2d43a809760b3202f8097cddaf4ed2fca02d640` and twice on the final tree, yielding 30 CPU samples per paired metric (10 warmups and 15 samples in each session). The workload uses a procedural 250 m chunk at 5 m spacing (51 × 51 vertices), with batches of ten mesh builds. All runs used Java 21.0.6 OpenJDK 64-Bit Server VM and the same host/configuration. The host reports arm64 while the JVM reports `Mac OS X x86_64`; core count and RAM were unavailable.

A follow-up isolates the production `TerrainGpuResourceManager` admission path with a fake handle and no GL context. The same 256 preallocated request keys and harness were run for 15 samples on pre-fix lifecycle commit `36aada1d9e4aeb7208ab5ba68d1c863cec220590` and the final implementation. Both runs used 128 handles and 64 MiB estimated-byte limits, with high-water 127 resident + 1 reserved and 15,825,408 estimated bytes (about 15.1 MiB). This is a focused comparison against the immediately preceding manager; the original pre-refactoring GPU admission was private to a GL-backed screen and cannot be measured headlessly. Bytes are estimates, not driver measurements.

## Paired CPU results

Values are median nanoseconds/op with median absolute deviation (MAD), followed by median allocated bytes/op. Allocation comes from `ThreadMXBean` on the calling thread; scheduler worker allocations are excluded.

| Metric | Baseline (30 samples) | Final (30 samples) | Observation |
|---|---:|---:|---|
| Mesh NEAR | 1,696,466 (MAD 558,256); 3,249,814 B | 1,212,272 (MAD 96,340); 3,335,010 B | Faster median; allocation +2.6%, final spread is broad across runs |
| Mesh MEDIUM | 1,053,398 (MAD 50,412); 1,989,291 B | 967,044 (MAD 104,117); 2,093,259 B | Faster median; allocation +5.2% |
| Mesh FAR | 886,304 (MAD 38,606); 1,656,371 B | 806,598 (MAD 52,846); 1,760,371 B | Faster median; allocation +6.3% |
| Surface query | 80,797 (MAD 4,006); 147,491 B | 78,024 (MAD 8,149); 150,550 B | Similar median; allocation +2.1% |
| Render coordination | 8,192 (MAD 2,198); 4,134 B | 5,320 (MAD 596); 4,134 B | Lower final median |
| Scheduler submit | 21,896 (MAD 6,354); 1,000 B | 17,062 (MAD 5,688); 1,000 B | Lower final median |
| Scheduler completion | 972,272 (MAD 61,874) | 982,333 (MAD 38,020) | Similar; median difference is within dispersion |
| Scheduler reported queue wait | 46,271 (MAD 17,042) | 35,166 (MAD 9,250) | Worker-scheduling sensitive; lower final median |
| Scheduler mesh build | 922,354 (MAD 41,354) | 937,084 (MAD 43,625) | Similar; median difference is within dispersion |
| GPU admission accounting (pre-fix vs final, 15 each) | 3,082 ns (MAD 114); 288 B/op | 3,154 ns (MAD 41); 288 B/op | +2.3% median time, within dispersion; same 127+1 count and 15,825,408 estimated-byte high-water |

The repeated run did not reproduce the earlier FAR mesh or scheduler-submit slowdown. Paired CPU timing medians are equal to or faster in the final tree except for small scheduler completion/build differences within MAD. Mesh allocation medians are 2.6–6.3% higher; the final allocation samples vary more between runs, so this remains an unresolved modest allocation increase rather than a claimed speedup. True GPU timing and total frame timing are not measured. Raw samples are in `metrics/phase3b4a2-renderer-{baseline,final}.csv` and `metrics/phase3b4a2-gpu-admission-{pre-fix,final}.csv`.
