# Deviations from the historical protocol (line L)

Line L is a separate campaign (`L`, plan `phase3b4a61-L-local-baseline-v1`). It
reuses the historical harness, cases, modes, warm-up/sample policy and the exact
repeatability formula, but it is **not** the historical C-only gate and cannot
replace it.

| # | Historical protocol | Line L in 6.1 | Consequence |
|---|---|---|---|
| 1 | Debian 13, linux/amd64, direct JVM, Corretto 23.0.2 Linux | macOS 26.3.1, arm64, direct JVM, Corretto 23.0.2 macOS arm64 | Values are not comparable across machines; no ratio to the VPS is computed |
| 2 | Six guest CPUs pinned with `taskset` | No pinning (unavailable on macOS); `-XX:ActiveProcessorCount=6` retained | Affinity is not exclusive; contention is reported through load averages |
| 3 | Immutable A/B/C release with SFTP approval markers | No release; the three forks run the same current revision `00271df` | The gate measures repeatability of the current code only |
| 4 | 10 warm-ups, 10 samples, 2000 ms stabilization | Same | Not a deviation |
| 5 | FULL export, 64 MiB budget, no truncation | Same | Not a deviation |
| 6 | RSS from `/proc/self/status` | `UNAVAILABLE` on macOS (`rss_bytes=-1`, summary `NA`) | Memory is reported as heap samples and max heap only |
| 7 | JFR optional diagnostic | Not used | Avoids perturbing the measured window; JFR belongs to 6.2 |
| 8 | 120-minute cumulative process ceiling for the campaign | Applied to the L experiment limit (actual 8.1 minutes) | The L limit is not transferred to H |
| 9 | C revision `08661c4d…` | Current revision `00271df…` | Even on identical hardware this would be a different source revision |

The measured JVM is launched from the `:core` research runtime classpath with
the same harness properties as the historical runner; harness v2 digest
`bcd330f2ef1924b3aea8a509640165a9bef5d6d977cca1830d05a215fb5d472b` is
recorded in every runtime environment. The Gradle build daemon (Java 21,
x86_64 under Rosetta) is not part of the measured JVM.
