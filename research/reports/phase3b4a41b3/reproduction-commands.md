# Reproduction commands

These commands document the direct-JVM workflow. The corrected package below is local-only and was not executed remotely. The campaign allowance for the completed VPS pilot is exhausted; do not use these commands to start more runs under that campaign. A new host qualification and an explicitly budgeted campaign are required before execution.

## Prepare a fresh local release

```sh
./benchmarks/scripts/build-local.sh \
  --platform linux/amd64 \
  --jdk-archive /path/to/amazon-corretto-23.0.2.7.1-linux-x64.tar.gz \
  --worktree-prefix <unique-local-prefix>
```

The command builds A/B/C in detached local worktrees and packages the runtime. No Docker is involved. Release packaging refuses to overwrite an existing frozen stage.

## SFTP delivery and host review

```text
sftp <authorized-ssh-alias>
cd benchmark-releases
put <RELEASE_ID>.tar.gz <RELEASE_ID>.tar.gz.uploading
put <RELEASE_ID>.tar.gz.sha256 <RELEASE_ID>.tar.gz.sha256.uploading
rename <RELEASE_ID>.tar.gz.uploading <RELEASE_ID>.tar.gz
rename <RELEASE_ID>.tar.gz.sha256.uploading <RELEASE_ID>.tar.gz.sha256
bye
```

Run only prepared commands over SSH; transfer only with SFTP:

```sh
ssh <authorized-ssh-alias> 'cd ~/benchmark-releases && sha256sum -c <RELEASE_ID>.tar.gz.sha256 && mkdir <RELEASE_ID> && tar -xzf <RELEASE_ID>.tar.gz -C <RELEASE_ID> && cd <RELEASE_ID>/<RELEASE_ID> && ./scripts/run-native.sh --phase prepare-jdk && ./scripts/run-native.sh --phase host-preflight --platform linux/amd64'
```

Retrieve the host report through SFTP, review it locally, and transfer the locally generated approval marker through SFTP. Use six CPUs from observed affinity; the runner rechecks the affinity and release checksums.

## Execute and retrieve a separately approved campaign

```sh
ssh <authorized-ssh-alias> 'cd ~/benchmark-releases/<RELEASE_ID>/<RELEASE_ID> && ./scripts/run-native.sh --phase repeatability --platform linux/amd64 --cpuset-cpus <six-observed-CPU-IDs> --warmups 10 --stabilization-millis 2000'
ssh <authorized-ssh-alias> 'cd ~/benchmark-releases/<RELEASE_ID>/<RELEASE_ID> && ./scripts/run-native.sh --phase package-results'
```

Download the result archive and sidecar with SFTP, then analyze locally:

```sh
python3 benchmarks/scripts/verify-result-archive.py <results.tar.gz>
python3 benchmarks/scripts/analyze-results.py \
  --results-dir <extracted-results> \
  --release-dir <local-release-stage> \
  --release-id <RELEASE_ID> \
  --platform linux/amd64 \
  --output-dir <local-analysis-output>
```

Comparison is permitted only after host and repeatability gates pass and the local analyzer issues the matching approval marker. Keep campaign process and invalid-attempt budgets across all runs; do not reset them by changing the release directory.
