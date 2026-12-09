# Performance root-cause analysis

RG05 was the original focus. In current counterbalanced blocks, C/A median ratios are 0.943 shared and 0.924 uncached; ranges 0.802–0.959 and 0.923–1.066. B/A varied in sign: uncached +10.2%, +29.6%, −15.3%; shared +3.3%, +10.9%, −27.6%. The known restricted outcome and exact field fingerprints remain unchanged. The original deterioration is not reproduced consistently.

Current material outliers are adaptive C/A ratios of 1.553 shared and 1.864 uncached in block three, and lake-free shared at 1.220 in one block. The final-C-only run returned adaptive medians to 163 ms shared and 188 ms uncached versus 254 ms and 338 ms in C block three. It is not a controlled A/B comparison and cannot identify the cause.

JFR CPU sites were similar across A/B/C: priority queue sift-down, `RegionalTerrainGenerator.generate`, VarHandle array indexing, integer comparisons, drainage ordering, and parent-route lake destination resolution. Common allocations included boxed integers, hash map resize/node arrays, hash sets, and list growth. No new result handoff method is a top hotspot. Route embedding measured about 2.6–5.2 ms against 180–338 ms total; known-unsatisfied route-stage delta is about 1.1–1.3 ms, too small to account for multi-hundred-ms spikes.

GC/scheduler variance, translated-host behavior, and unpinned activity are plausible, unconfirmed explanations. JFR GC pause totals were A/B/C 591/467/464 ms over diagnostic process runs; this alone does not establish correlation with the outlier samples. JFR and in-call stage metrics add overhead. No code change is justified without a measured mechanism. Status: `INCONCLUSIVE`; repeat on native/pinned host and correlate per-sample scheduling and GC before asserting no regression.
