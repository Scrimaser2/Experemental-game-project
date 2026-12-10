# Regional routing benchmark infrastructure

This module provides the local A/B/C build, SFTP delivery, VPS host qualification, direct JVM execution, Linux telemetry, result integrity, and local analysis for Phase 3B.4a.4.1b.3. It reuses `core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bRuntimeBenchmark.kt`; production routing algorithms are unchanged.

The Phase 3B.4a.4.1b.2 verdict remains `PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE`. The VPS is a build-free execution host. The owner selected direct JVM execution, so the benchmark runs as a normal Java process without Docker, cgroup memory limits, a private network namespace, or a non-root account. Those differences are written into the release and each run manifest. Six CPUs are pinned with `taskset`; the host's inherited cgroup quota remains unchanged.

## Runtime and source identity

The release contains separately compiled runtime classpaths for A, B, and C. Each was built locally in a detached Git worktree with one copied benchmark harness and Amazon Corretto 23.0.2. The release includes the target-native Linux x64 Corretto archive and checksums for every payload. The VPS needs no Gradle, Kotlin compiler, project checkout, or network access to compile or fetch dependencies.

Every timed run uses the harness `FULL` evidence export and a frozen 64 MiB compressed-stream budget. The runner and local analyzer reject missing samples, incomplete export, truncation, or a persisted-row count that differs from all requested case/mode measurements. Do not use `SUMMARY` output for qualification: it intentionally omits passing rows.

## Local release build

The inspected VPS is Debian 13, Linux x86_64 (`linux/amd64`). The official Corretto archive is pinned by SHA-256 in `package-release.py`. Download it locally and verify it before building:

```sh
curl --fail --location --output /private/tmp/amazon-corretto-23.0.2.7.1-linux-x64.tar.gz \
  https://corretto.aws/downloads/resources/23.0.2.7.1/amazon-corretto-23.0.2.7.1-linux-x64.tar.gz
echo '0370c1b48048e55619eff9beace91077da9ece35d4a57d0c5513cd546341c09c  /private/tmp/amazon-corretto-23.0.2.7.1-linux-x64.tar.gz' | shasum -a 256 -c -
./benchmarks/scripts/build-local.sh --platform linux/amd64 \
  --jdk-archive /private/tmp/amazon-corretto-23.0.2.7.1-linux-x64.tar.gz \
  --worktree-prefix rpg-benchmark-phase3b4a41b3-20261210T094804Z-f9730246822a
```

The script refuses to overwrite a frozen stage. Corrections receive a new release identity. The deployable tarball (about the JDK archive size) is separate from the compact review archive.

## SFTP delivery and host review

Transfer the `.tar.gz` and `.sha256` using SFTP with temporary names. Rename only after both transfers complete. SSH is used only to run prepared commands; do not use SCP, rsync, Git, CI, or remote downloads for project artifacts.

```text
sftp <authorized-ssh-alias>
cd benchmark-releases
put research/build/artifacts/phase3b4a41b3/<RELEASE_ID>.tar.gz <RELEASE_ID>.tar.gz.uploading
put research/build/artifacts/phase3b4a41b3/<RELEASE_ID>.tar.gz.sha256 <RELEASE_ID>.tar.gz.sha256.uploading
rename <RELEASE_ID>.tar.gz.uploading <RELEASE_ID>.tar.gz
rename <RELEASE_ID>.tar.gz.sha256.uploading <RELEASE_ID>.tar.gz.sha256
bye
```

On the VPS, verify the archive, extract to a unique release directory, prepare the bundled JDK, and run a fresh 60-second host snapshot:

```sh
ssh <authorized-ssh-alias> 'cd ~/benchmark-releases && sha256sum -c <RELEASE_ID>.tar.gz.sha256 && mkdir <RELEASE_ID> && tar -xzf <RELEASE_ID>.tar.gz -C <RELEASE_ID> && cd <RELEASE_ID>/<RELEASE_ID> && ./scripts/run-native.sh --phase prepare-jdk && ./scripts/run-native.sh --phase host-preflight --platform linux/amd64'
```

Retrieve `results/host-preflight-<UTC>.txt` with SFTP. Inspect CPU affinity, inherited cgroup limits, memory and swap, storage, existing workloads, pressure, steal, and the 60-second idle observation. Do not interpret unavailable values as zero or infer exclusive physical cores from a VPS tariff. Generate a local host approval only after reviewing the retrieved report, and send that marker to the release's `results/` using SFTP.

## Repeatability gate

Choose six CPU IDs from the recorded effective affinity. For this host, `0-5` are permitted and `6-7` remain available to the guest OS. This does not imply exclusive physical cores. The runner permits only one JVM at a time, verifies checksums on every invocation, applies `taskset`, and caps the total benchmark-process budget at 120 minutes.

```sh
ssh <authorized-ssh-alias> 'cd ~/benchmark-releases/<RELEASE_ID>/<RELEASE_ID> && ./scripts/run-native.sh --phase repeatability --platform linux/amd64 --cpuset-cpus 0-5 --warmups 10 --stabilization-millis 2000'
```

Three independent C JVMs cover RG03 adaptive-routing, RG05 known-unsatisfied and RG04 lake-bearing-scoped-balance in both generation modes. The 5% repeatability signal applies to each case/mode's wall time, generation-thread CPU, and allocation. Review the retrieved results locally with `analyze-results.py`. Do not start A/B/C comparison if the host or repeatability gate fails. A single justified adjustment and a second bounded pilot require a written local analysis and approval; the process ceiling is six successful C-only JVMs. The approved repeatability adjustment marker records the adjusted warm-up and unchanged stabilization policy. For a second pilot, call the runner with `--round 2 --approval <results>/repeatability-adjustment-approval.txt` and the approved `--warmups` value. Round 2 requires all three retained round-1 successes and continues the same process-minute and invalid-attempt state.

## Comparison and retrieval

Only a local analysis that passes the host and C repeatability gates emits the comparison approval marker. Transfer it by SFTP, then run all six predeclared orders sequentially. The campaign stops at 18 successful JVMs, three invalid attempts, or 120 cumulative process minutes. It retains failed runs and does not repeat runs to seek favorable timings.

```sh
ssh <authorized-ssh-alias> 'cd ~/benchmark-releases/<RELEASE_ID>/<RELEASE_ID> && ./scripts/run-native.sh --phase comparison --platform linux/amd64 --cpuset-cpus 0-5 --approval results/comparison-qualification-approval.txt --warmups 10 --stabilization-millis 2000'
ssh <authorized-ssh-alias> 'cd ~/benchmark-releases/<RELEASE_ID>/<RELEASE_ID> && ./scripts/run-native.sh --phase package-results'
```

Download the result archive and checksum through SFTP, verify it locally before extraction, and run `analyze-results.py` against the immutable local release. The analyzer checks runtime identity, all seven field fingerprints, mode and scenario coverage, protocol stages, checksums, and the experiment budgets. Its small-sample bootstrap result is not pooled with earlier macOS measurements.

## Evidence and limits

`runtime-evidence.csv.gz` includes every primary sample and field fingerprint. `research-export-summary.json` verifies full persistence and the export budget. `protocol-stages.csv` separates JVM start, numerical/fingerprint warm-up, and stabilization; it also records JIT and allocation counters. Linux RSS is read from `/proc/self/status` inside the JVM. `linux-telemetry.csv` retains timestamps plus `/proc` and cgroup observations before, during, and after each run. Missing kernel metrics remain explicitly unavailable.

This release uses the same pinned JVM, heap flags, CPU affinity, harness, and source class identity for A/B/C. Direct execution has no container memory ceiling, swap cap, network isolation, or rootless protection; the reports state those limits. Infrastructure completion alone does not qualify performance. The previous INCONCLUSIVE verdict is preserved unless a complete campaign satisfies the existing thresholds.
