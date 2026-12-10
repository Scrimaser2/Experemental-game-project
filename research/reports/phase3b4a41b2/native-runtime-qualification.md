# Native JVM qualification

## Host

- macOS `26.3.1` (build `25D771280a`), Darwin kernel `25.3.0`, ARM64.
- MacBook Pro `MacBookPro18,3`, Apple M1 Pro, eight cores (six performance + two efficiency), 16 GiB RAM.
- AC power; low power mode disabled. Memory pressure inspection reported 69% free. CPU affinity and thermal sensor state were unavailable. Some `sysctl` swap reads were denied.
- The user chose to proceed under the current machine load. No unrelated process was stopped, and exclusive CPU isolation is not claimed.

## Primary JVM

The benchmark ran on Amazon Corretto OpenJDK `23.0.2+7-FR` ARM64 at `/Users/redcollar/Library/Java/JavaVirtualMachines/corretto-23.0.2-1/Contents/Home`. In-process evidence for every run records Java 23.0.2, Amazon vendor, `os.arch=aarch64`, eight visible processors, 2 GiB maximum heap, `-Xms512m -Xmx2g -XX:+UseG1GC`, G1 collectors, and support for thread allocation, generation-thread CPU, process CPU, and compilation-time counters. The benchmark worktrees temporarily selected Java 23 because repository daemon criteria request Java 21 and no Java 21 ARM64 installation exists. The main worktree's project compatibility and daemon criteria were not changed.

The repository-wide `./gradlew check` and final tests in the main worktree were executed using the cached Temurin 21.0.6 x86_64 Gradle daemon/test worker because its checked-in daemon criterion requests 21; this does not change the pinned benchmark runtime. `:android:compileDebugKotlin` completed successfully.

## Translated-runtime diagnostic

One C-only run used Eclipse Temurin `21.0.6+7` x86_64 under translation on the same host, with the same harness SHA, heap and G1 collector. It completed ten warmups and ten measurements for RG01, RG03 and RG05 in both modes and matched all 420 field-hash records against each comparable native C process. This diagnostic is not a native-versus-source revision comparison.

The descriptive wall-time ratios (translated x86_64 process median divided by the median of the three native pipeline-3 C repeatability process medians) are:

| Case | Mode | x86/native ratio |
|---|---|---:|
| RG03 adaptive-routing | uncached | 1.188 |
| RG03 adaptive-routing | shared-contracts | 1.128 |
| RG05 known-unsatisfied | uncached | 0.927 |
| RG05 known-unsatisfied | shared-contracts | 0.582 |
| RG01 qualified-lake-free | uncached | 1.378 |
| RG01 qualified-lake-free | shared-contracts | 1.212 |

The direction varies by scenario and mode. JDK version/vendor and architecture both differ, so these numbers establish runtime sensitivity only; they do not isolate translation as the cause of the earlier anomaly. Detailed properties are retained in each run directory and `performance/native-run-index.csv`.
