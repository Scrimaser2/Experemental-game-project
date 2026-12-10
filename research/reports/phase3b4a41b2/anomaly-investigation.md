# Anomaly investigation

## Detection and retained flags

The non-exclusion diagnostic rule is defined in `benchmark-methodology.md`. The analyzer flagged 354 primary A/B/C samples across 23 matched processes. Of those flags, 352 had at least one timestamped GC notification overlap and 137 had a JVM compilation-time delta above 25 ms. These are overlaps/coincidences, not causal attributions; notification overlap is not an exact pause sum. Every sample remains included.

The most severe unprofiled primary example is priority block 01 revision A, RG05 uncached sample 0: 3,459.9 ms wall, 670.4 ms generation-thread CPU, 30 ms GC notification overlap and no material JIT delta. The large wall/thread gap is not accounted for by the recorded GC/JIT values. That run also showed strong external CPU activity, but the snapshot does not assign the whole gap to a named process.

One profiled pipeline-3 diagnostic sample reached 5,627.7 ms wall and 275.7 ms thread CPU with 28 ms GC overlap. Profiled timing is excluded from primary comparisons. The pipeline-3 JFR captured 27 compilation events over 24 seconds, including `RegionalBoundaryPreparation.prepare`, `RegionalDrainageResolver.resolve`, lake generation and the post-generation `hashResult` path. A first schema-2 profile had already identified late C2 compilation of the fingerprint path; this motivated adding fingerprint/repeatability work to warm-up. The second profile showed JIT activity remained. Both JFR processes exhaust the two-process profile allowance.

## Correlation checks

- Allocation remained near-identical in the primary outlier populations, so no measured byte increase explains the largest wall spikes.
- Per-sample generation-thread CPU sometimes rises with wall time, but several large samples have much larger wall than thread CPU. That gap can include off-thread work, blocking, scheduling, GC or other JVM activity; it is not itself a scheduler-delay measurement.
- GC notifications overlap many flagged samples, but durations are commonly small relative to wall outliers. GC count/time counters and notification durations do not form an exact per-sample stop-the-world accounting identity.
- JIT deltas are present in some samples but absent in other severe examples; the JVM compilation-time counter may aggregate compiler threads.
- Host snapshots show competing user/system activity. No user process was stopped and no benchmark JVMs overlapped.

These observations support unresolved environmental/JVM variability. They do not identify a revision-dependent algorithmic mechanism or justify a production correction. Full raw flags and per-sample telemetry are in `performance/native-anomalies.csv` and `native-raw-samples.csv`; selected JFR event summaries are retained next to their diagnostic run manifests.
