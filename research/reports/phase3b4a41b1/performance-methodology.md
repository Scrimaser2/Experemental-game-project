# Performance methodology

## Counterbalanced A/B/C

A is pre-routing `1cda2f3`, B extracted `2253879`, C final candidate `08661c4`. Three blocks used schedules A→B→C, B→C→A and C→A→B in isolated processes, without overlapping benchmark JVMs. All five fixed scenarios and both `uncached` and `shared-contracts` modes ran, with five warmups and ten measured samples per case/mode. Primary stage metrics are disabled. Each run has 110 bounded evidence records, zero truncation, per-thread allocated bytes, sampled heap, GC counts/time, RSS, status and field fingerprints. Raw `.csv.gz`, protocols and normalized median/MAD/IQR/min/max are retained.

The primary benchmark runs on macOS 26.3.1, MacBook Pro M1 Pro 16 GiB/8 CPUs, with an OpenJDK 21.0.6 x86_64 process and 2 GiB max heap under translation on an ARM64 host. Gradle launcher reports JDK 24; configured benchmark runtime is JDK 21. This mismatch limits reproducibility. Protocol files use a shorthand `selection=all`; runner selection is explicit by case key, but artifact summaries prove all five scenarios were persisted. The final supplemental run records exact case selection.

A final-C-only supplemental run uses the final production revision, same corpus, five warmups/ten samples, metrics disabled, 110 records/zero truncation and 700 hashes. It is diagnostic rather than a fourth counterbalanced block.

JFR A/B/C runs with metrics enabled are summarized, not retained as ~90 MB recordings. Profiles compare broad CPU/allocation/GC sites, not primary timing. Cumulative allocations, sampled live heap, and RSS are separate quantities.
