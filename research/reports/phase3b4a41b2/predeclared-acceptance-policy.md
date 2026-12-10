# Predeclared acceptance policy

This protocol was fixed before native comparative measurements. The independent experimental unit is one isolated benchmark JVM process. The ten measured calls inside a process are retained, but they are not treated as ten independent replications.

## Runtime and fixed configuration

- Primary runtime: Amazon Corretto OpenJDK `23.0.2+7-FR`, ARM64, at `/Users/redcollar/Library/Java/JavaVirtualMachines/corretto-23.0.2-1/Contents/Home`.
- JDK 21 ARM64 is not installed. The repository requests a Java 21 Gradle daemon and the cached JDK 21.0.6 is x86_64. The benchmark worktrees temporarily override that daemon criterion to Java 23 and restrict Gradle discovery to the exact Corretto 23 path. Automatic toolchain download is disabled. Production Gradle/JVM compatibility files in the main worktree are not changed.
- Benchmark JVM: `-Xms512m -Xmx2g -XX:+UseG1GC`; default tiered compilation remains enabled. No compilation or optimization flags are changed between revisions.
- The Gradle launcher, daemon, benchmark process, and tests use the same pinned Java home for native verification. Runtime properties and loaded class identities are captured inside the benchmark JVM.
- A separate translated diagnostic uses the existing Eclipse Temurin `21.0.6+7` x86_64 runtime on the same C revision. It uses the same heap and collector flags; it is a runtime sensitivity comparison, not a source-revision comparison.

## Cases, modes, and replication plan

- Warm-up sufficiency pilot: three independent native C processes for RG01, RG03 and RG05 with five warmups; these are retained as pilot evidence and are not used in acceptance comparisons because JIT compilation continued during measured operations.
- Revised Stage 1: three independent native C processes for RG01, RG03 and RG05, in `uncached` and `shared-contracts` modes, with ten warmups. The accepted warm-up pipeline includes generation, the same regional fingerprint calculation used after each measured generation, and repeatability validation against the first warm-up result.
- Stage 2: six counterbalanced A/B/C blocks for those three priority cases and both modes, in the fixed order `ABC`, `BCA`, `CAB`, `ACB`, `CBA`, `BAC`.
- Stage 3: three further matched blocks for all five established cases and both modes, using `ACB`, `CBA`, `BAC`. The full corpus is run only after reviewing Stage 1 and Stage 2 variability and anomaly results.
- Every acceptance case/mode/process uses ten warmups followed by ten measured operations. Mode order alternates within each case exactly as in the shared harness. All process outputs are retained. The five-warmup C pilot is retained separately and is excluded from all A/B/C acceptance calculations.
- At most two diagnostic JFR processes may be run, only when primary samples show a material anomaly. Both allowed JFR processes have now been used: one with schema 2 before the warm-up pipeline amendment and one with pipeline 3. A production correction, if justified, permits at most three further matched A/B/C confirmation blocks. The total ceiling is 47 benchmark JVM processes and two hours of primary measurement wall time. The pre-execution budget estimate was superseded by the completed run inventory below. The successful native inventory now contains 41 distinct process runs (including pilots and both JFR diagnostics), plus one translated C diagnostic. Three interrupted/invalid attempt directories are retained separately; together with the 42 validated runs, the inventory has 45 recorded attempts, leaving two of the 47 attempt slots unused. The cumulative elapsed windows of the 41 successful native processes sum to 93.59 minutes, within the 120-minute ceiling. Both permitted JFR processes were used; no additional JFR profiling is allowed. Exhausting either ceiling without adequate evidence yields `INCONCLUSIVE`.
- No process is excluded for a slow or unfavorable result. A process is invalid only for interruption/nonzero exit, incomplete samples or fingerprints, wrong source/class identity, wrong JVM/version/architecture/options, overlapping benchmark JVMs, or a separately documented materially invalid host condition. Invalid runs remain retained with their reason.

## Metrics and analysis

Primary metrics are per-process medians for elapsed wall time, generation-thread CPU time, and current-thread allocation bytes. Secondary metrics are sample-level process CPU time, JVM uptime/wall timestamps, GC counters and timestamped GC notifications, JIT compilation-time deltas, heap, and RSS. GC collection-time counters and JMX notification durations are reported separately; neither is treated as an exact stop-the-world pause sum. Safepoint/JIT/CPU profiling, when triggered, is performed in separate JFR diagnostic processes and is not mixed with primary timing.

For every case and mode, report each process's median, min/max, IQR, and MAD; report all matched block ratios in directions B/A, C/B, and C/A. Ratios above 1 indicate deterioration. Report the median matched ratio and a 95% percentile bootstrap interval over independent matched process blocks, with fixed seed `341b2` and linear interpolation for bootstrap quantiles; retain the block ratios so the small-sample limitations remain visible. Do not pool samples across processes or average supported and restricted scenarios together. Cached-provider lookups are excluded from generation gates.

## Practical thresholds

- A deterioration up to 5% is a variability review signal.
- A deterioration above 5% and up to 10% requires matched evidence and an explanation.
- A reproducible deterioration above 10% is a significant regression and requires a measured revision-dependent mechanism before production changes.
- Qualification requires each required case/mode and each contrast to have a median wall-time, thread-CPU, and allocation ratio no greater than 1.05, and the 95% upper interval for final C/A to remain below 1.10. Isolated >10% blocks are reviewed against CPU, allocation, GC/JIT timestamps, and host snapshots; they are not erased by favorable aggregation.
- If a median lies above 1.05, the relevant interval reaches or exceeds 1.10, or a repeatable >10% block pattern remains unexplained, the outcome is `INCONCLUSIVE` or `REGRESSION_CONFIRMED` according to whether the evidence is revision-dependent. Failure to reject equality is not treated as equivalence.
- RG05 remains `UNSATISFIED_CONSTRAINTS`; its runtime is assessed separately and does not qualify its geography.

## Protocol amendment before A/B comparison

The first three C-only pilot processes used five warmups. JIT compilation-time deltas above 25 ms occurred in 18–22 of the 60 measured generation calls in each process; one call recorded 5,866 ms of aggregate compilation-thread time. Because the measurement is a JVM compilation-time counter and may aggregate concurrent compiler threads, it is treated as evidence of compilation activity rather than as an elapsed-time component. This activity makes the five-warmup configuration insufficient for a steady-runtime comparison. The next three C-only pilots used ten warmups and still showed substantial JIT deltas, so those results are retained as a second warm-up pilot rather than as the final repeatability stage.

A source review then found the schema 1 allocation counter began before JVM/CPU/GC observations and ended after CPU/JIT observations. That meant its allocation window included observer work outside `generate`. Before any A/B measurements, schema 2 moved the thread-allocation start/end reads immediately around the timed action, adjacent to the monotonic wall-time boundaries. All acceptance runs use this corrected schema, ten warmups, and identical benchmark code. Both pilot sets remain intact and are excluded from acceptance calculations.

Before any A/B comparison, the schema 2 JFR diagnostic recorded a C2 compilation of `TerrainHierarchyPhase3A2bReplay.hashResult` during the measured series. The fingerprint is computed after the timed generation call, so its compilation did not contribute to that call's wall time, but could overlap a later sample. The final pipeline 3 harness therefore runs generation, regional fingerprinting, and repeated-result validation during every warm-up. It retains schema 2 measurement boundaries and ten warm-ups. The three prior schema 2 C-only processes and JFR process remain diagnostic evidence and are excluded from final repeatability and A/B/C comparisons. The pipeline 3 repeatability stage is the final harness-stability check; no further measurement-protocol changes will be made after it.

Stage 1 review after pipeline 3: all three C processes passed runtime and sample validation, but wall/thread-CPU process-median ranges exceeded the practical 5% variability signal in every priority case/mode. Allocation medians were stable within 0.2%. The targeted second JFR process confirmed ongoing generation and fingerprint C2 compilation. The counterbalanced priority stage is retained to assess matched revision ratios under the observed host/runtime conditions; Stage 3 remains gated on its variability and anomaly review. These findings do not alter the predeclared acceptance thresholds or permit outcome-based sample exclusion.



## Final execution accounting

- Validated runs: 42 total (41 native ARM64 and one translated x86_64 C diagnostic). The independent runtime/class-identity audit reports 42 identities audited and zero failures.
- Primary matched comparisons: six priority blocks × three cases × two modes and three full-corpus blocks × five cases × two modes; each benchmark process used ten warmups and ten measured samples per case/mode.
- Three incomplete/invalid attempt directories remain in the evidence tree with their histories; no result was excluded because it was slow or unfavorable.
- Total recorded attempts: 45 against the predeclared 47 ceiling; two attempt slots remain. Successful native process elapsed windows sum to 93.59 minutes against the 120-minute ceiling. Two of two allowed JFR diagnostics were used.
- Stage 1 repeatability failed the 5% time-stability signal before comparison. The protocol nevertheless completed the planned matched priority and full corpus; these conditions remain limitations in interpretation, not post-hoc exclusion grounds.
- Acceptance gates remain unchanged. The final strict verdict is `PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE`.
