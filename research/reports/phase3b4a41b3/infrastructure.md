# Direct-JVM benchmark infrastructure

The reusable `benchmarks/` module prepares A/B/C locally, packages a target-native JDK and checksummed runtime, performs read-only VPS qualification, runs one Java process at a time, collects Linux telemetry, packages evidence, and analyzes results locally. The VPS receives no Gradle build, compiler, source checkout, or dependency resolution. Docker is not used.

## Export validation

The corrected immutable release and every timed run require `FULL` evidence with a 64 MiB compressed-stream budget. The remote runner verifies the requested row count, persisted row count, and zero truncation. The local analyzer independently checks the run manifest, JVM arguments, export summary, and budget. A SUMMARY export can no longer qualify a run.

## Release and campaign status

- Initial executed release: `rpg-benchmark-phase3b4a41b3-20261210T110435Z-7c4495d39d83`, SHA-256 `a2c2aca4ac03507da30c9aae446e341008aa00495550d619f974b299cd670981`. It is immutable and its SUMMARY results remain invalid for repeatability.
- Corrected executed release: `rpg-benchmark-phase3b4a41b3-20261210T114307Z-a3f319d17a11`, SHA-256 `da23d1bf73aa90c786b202f366bfe2e51b15a661a7c997eedcda826b2c0664d9`; manifest SHA-256 `8ada10a1996372cc2ff98f4d9382c36ac4f34bc0c52990ae7d4388cf39006788`.
- The corrected campaign ran six valid C-only JVMs across two rounds. FULL exports and fingerprints passed; repeatability failed both rounds. The sole approved adjustment increased warm-ups from 10 to 20 while preserving 2,000 ms stabilization and all thresholds. Round 2 failed, so comparison was not authorized.
- Corrected result archive: `phase3b4a41b3-results-20261210T123054Z.tar.gz`, SHA-256 `a876f179738765c50bb77a6560d4dd82de17baedac89f58c8d83b304a59f5843`.

## VPS limitations

Execution ran as root on a Debian 13 KVM guest with eight guest-visible CPUs. The JVM was pinned to six guest CPUs, without an explicit memory cap or network isolation. Host qualification passed for the observed snapshot only; it does not prove exclusive physical cores. The analyzer also reports unavailable telemetry fields explicitly rather than treating them as zero. Performance remains blocked by repeatability, not host qualification.
