# Phase 3B.4a.4.1b.3 — Final VPS execution report

## Decision

**Regional routing performance is `PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_BLOCKED_REPEATABILITY`.** The previous `PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE` verdict remains unchanged. The host snapshot passed qualification and all six corrected C-only JVM runs produced valid full evidence, but the latest repeatability round exceeded the fixed 5% gate. A/B/C comparison was therefore blocked by protocol and was not run.

## Why there are no A/B/C measurements

The first release (`rpg-benchmark-phase3b4a41b3-20261210T110435Z-7c4495d39d83`) ran successfully but exported `SUMMARY`: each JVM evaluated 60 samples and retained only 20. Those three attempts were not admissible for the repeatability comparison.

A corrected immutable release then used `FULL` export with a 64 MiB budget. Round 1 produced complete samples, but cross-process repeatability failed. The only approved adjustment increased warm-ups from 10 to 20 while keeping the 2,000 ms stabilization, JVM options, cases, sample counts, host, CPU affinity, and 5% thresholds fixed. Round 2 still failed repeatability. The approval note explicitly requires stopping after that result, so no comparison JVM was started. No A/B/C ratios are available or claimed.

## Corrected campaign

- Release: `rpg-benchmark-phase3b4a41b3-20261210T114307Z-a3f319d17a11`; release SHA-256 `da23d1bf73aa90c786b202f366bfe2e51b15a661a7c997eedcda826b2c0664d9`; manifest SHA-256 `8ada10a1996372cc2ff98f4d9382c36ac4f34bc0c52990ae7d4388cf39006788`.
- Runtime: bundled Amazon Corretto 23.0.2.7.1, Linux x64; SHA-256 `0370c1b48048e55619eff9beace91077da9ece35d4a57d0c5513cd546341c09c`.
- Target: Debian 13, Linux x86_64 (`linux/amd64`), KVM guest; eight guest-visible CPUs and about 15.5 GB available memory at preflight.
- Execution: direct JVM, no Docker, UID 0, CPUs 0–5 pinned. No explicit memory limit or network isolation. Host qualification is for the observed snapshot only; it does not establish dedicated physical cores.
- Round 1: three C processes, 10 warm-ups, 2,000 ms stabilization; elapsed 109, 111, and 111 seconds. All runs had FULL 60/60 exports, zero truncation, valid telemetry, and matching fingerprints. Repeatability failed.
- Round 2: three C processes, 20 warm-ups, 2,000 ms stabilization; elapsed 131, 135, and 130 seconds. All runs had FULL 60/60 exports, zero truncation, valid manifests, and matching fingerprints. Repeatability failed again.
- Combined corrected campaign: six valid C-only JVMs, zero invalid attempts, 12.116667 benchmark-process minutes. A/B/C comparison: 0/18 processes, blocked by repeatability.

## Round 2 gate evidence

The 5% relative-spread gate failed on 10 of 18 case/mode/metric combinations. Adaptive-routing allocations varied 12.92% uncached and 13.23% with shared contracts. Additional failures included shared-contract adaptive-routing wall time (6.81%) and thread CPU (8.64%), uncached adaptive-routing thread CPU (7.11%), known-unsatisfied allocation (6.30–7.19%), and lake-bearing allocation (11.75–12.40%). Cross-revision field fingerprints remained `PASS`. Full per-metric values and protocol evidence are in [the R2 analysis](analysis/repeatability-r2-corrected/acceptance-report.md) and [analysis JSON](analysis/repeatability-r2-corrected/analysis.json).

The raw corrected result archive is [phase3b4a41b3-results-20261210T123054Z.tar.gz](phase3b4a41b3-results-20261210T123054Z.tar.gz), SHA-256 `a876f179738765c50bb77a6560d4dd82de17baedac89f58c8d83b304a59f5843`; its extracted payload checksums were verified locally.

## Repository verification

- `./gradlew architectureCheck` — passed.
- `python3 -m unittest discover -s benchmarks/tests -v` — 26 tests passed.
- Python bytecode compilation and `bash -n` for benchmark scripts — passed.
- `./gradlew check` — failed at `:core:detekt` with 272 existing findings across production and research sources. Thresholds and suppressions were not weakened.
- Benchmark repeatability gate — failed; the performance comparison remains blocked.

See [repeatability analysis](repeatability-analysis.md), [host qualification](host-qualification.md), [infrastructure](infrastructure.md), [verification](verification.md), [reproduction commands](reproduction-commands.md), and [evidence manifest](evidence-manifest.json).
