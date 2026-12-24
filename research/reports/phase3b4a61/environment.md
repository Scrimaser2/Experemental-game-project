# Environment - Phase 3B.4a.6.1 line L

Observed 2026-12-23 (UTC) in `/Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/impl`
(`phase3b4a61-performance-baseline`, revision `00271df00ace3074c6c4ee8021ebed44d3897aeb`).
Raw capture: `runs/env-01/environment.txt` in the external work directory.

| Item | Value |
|---|---|
| Host OS | macOS 26.3.1 (25D771280a), Darwin 25.3.0, arm64 |
| CPU | Apple M1 Pro |
| Physical / logical cores | 8 / 8 |
| Memory | 17179869184 bytes (16 GiB) |
| Swap | 11264 MiB total, ~9975 MiB used at capture time (encrypted swap) |
| Disk | 460 GiB volume, 28 GiB free on `/System/Volumes/Data` at capture (declared minimum for the benchmark output is 15 GiB) |
| Power | AC power, battery 100% charged |
| Architecture of the shell | arm64, `sysctl.proc_translated=0` |
| Benchmark JVM | Amazon Corretto 23.0.2.7.1, `os.arch=aarch64`, native arm64 (no Rosetta translation) |
| Default `java` | OpenJDK 24 (x86_64, Oracle) - **not** used for measurements |
| Gradle wrapper | 9.5.1 |
| Gradle daemon JVM | criteria pinned to Java 21 (`gradle/gradle-daemon-jvm.properties`), provisioned Adoptium 21.0.6 x86_64 under Rosetta; the daemon is not the measured JVM |
| Kotlin | 2.3.21 |
| Locale | C.UTF-8 |
| Timezone | MSK (+0300) |
| Container | none (macOS host) |
| CPU affinity pinning | unavailable on macOS (`taskset` is Linux-only); no pinning applied to the measured JVM |
| Thermal throttling | not observable with the available tools: `UNAVAILABLE` |
| GPU | not used by the measured workload |

## Background load at capture

Load average was `22.80 35.83 38.98` on 8 logical cores, with
`Virtualization.VirtualMachine` (~61% CPU), WindowServer, ecosystemd,
BackgroundShortcutRunner, OpenCode and Codex helpers among the top consumers.
These processes belong to the owner and were **not** stopped. Per-fork load
averages are recorded in each `run-meta.txt`:

| Fork | load average before | load average after |
|---|---|---|
| fork1 | 18.37 33.27 37.92 | 15.79 27.57 35.10 |
| fork2 | 15.09 27.03 34.82 | 31.93 27.73 33.73 |
| fork3 | 33.62 28.15 33.85 | 16.65 23.64 31.39 |

A third-party build process `/Users/redcollar/Desktop/s3 replatform/target/debug/deps/replatform_app-da0e7fb583c35911`
(PID 21071) was observed at ~288% CPU during the measurement window. It was
not started by this task and was not stopped; it is part of the recorded
environment contention.

This contention is the observed explanation for the timing spread; it is not
used to reject any run. All three forks produced complete, valid evidence.

## JVM used for the measured workload

```
-Xms512m -Xmx2g -XX:+UseG1GC -XX:ActiveProcessorCount=6
-Dterrain.benchmark.revision=00271df00ace3074c6c4ee8021ebed44d3897aeb
-Dterrain.benchmark.warmups=10 -Dterrain.benchmark.stabilizationMillis=2000
-Dterrain.benchmark.cases=adaptive-routing,known-unsatisfied,lake-bearing-scoped-balance
-Dterrain.benchmark.isolated=false -Dterrain.benchmark.providerObservation=false
-Dterrain.research.export=FULL -Dterrain.research.fullBudgetBytes=67108864
```

The measured JVM is launched directly from the `:core` research runtime
classpath (exported with `export-runtime.gradle`-equivalent local init script
`runs/print-classpath.gradle`); the Gradle daemon only compiles. Harness v2
digest observed at runtime: `bcd330f2ef1924b3aea8a509640165a9bef5d6d977cca1830d05a215fb5d472b`.

## Unavailable telemetry

- Peak RSS: `UNAVAILABLE` on macOS - the harness reads `/proc/self/status`,
  which does not exist here; `rss_bytes` is `-1` and summary RSS is `NA`.
- GC pause durations: only G1 cumulative counters and GC notification events
  are available; they are not exact stop-the-world pause measurements.
- VRAM/GPU: `UNAVAILABLE` - no GPU workload was measured and no RGBA buffer
  size is reported as VRAM.
- Thermal state and CPU frequency: `UNAVAILABLE` with the available tools.
