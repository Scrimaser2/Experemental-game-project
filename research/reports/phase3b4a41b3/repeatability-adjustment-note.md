# Single repeatability adjustment approval note

Round 1 used ten numerical/fingerprint warm-ups and 2,000 ms stabilization. All three C processes produced complete FULL exports, 60/60 persisted rows, matching field fingerprints, and valid telemetry files. The unchanged 5% gate failed on discrete cross-process allocation regimes and RG05 timing variation.

The observed adaptive-routing allocation medians were 573.60, 532.33, and 573.60 MiB uncached, with within-process sample ranges under 0.1 MiB. Shared-contract medians were 561.20, 519.93, and 561.20 MiB. This reproduces the two process-level allocation regimes; it is not random variation between samples within a process. RG05 uncached wall medians were 357.18, 350.05, and 384.92 ms (9.96% max/min spread).

JIT compilation continued during the ten warm-ups: the summed JIT compilation-time deltas were 31,277, 24,815, and 22,255 ms across each process's numerical and fingerprint warm-up rows. Compilation deltas remained nonzero in late warm-up indices, including several multi-second compilation bursts. This is sufficient evidence to test one bounded increase in warm-ups; it does not prove JIT state caused the allocation regime.

Adjustment: increase warm-ups from 10 to 20 for the next three independent C-only JVMs. Keep stabilization at 2,000 ms, all JVM options, scenarios, cache modes, sample counts, host, CPU affinity, and acceptance thresholds unchanged. Retain the three round-1 processes and assess round 2 separately. If the second pilot does not pass, stop repeatability and do not start A/B/C comparison.
