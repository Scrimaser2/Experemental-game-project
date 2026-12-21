# Reproduction (Phase 3B.4a.5.4.4)

Date: 2026-12-21. Task worktree `~/.codex/worktrees/phase3b4a544/impl`
(branch `phase3b4a544-impl`, from `8915914`), implementation commit
`9af723178cf5879ff206e86d99399fd03520679e`. Owner worktree
`/Users/redcollar/Desktop/rpg` was never reset or cleaned.

## Environment

Darwin arm64, Gradle 9.5.1 wrapper, project Kotlin 2.3.21, Detekt 2.0.0-alpha.3,
JDK 21 toolchain (Gradle-selected), Python 3.14 for verification tools.
`local.properties` (Android SDK path, gitignored) was copied from the owner tree
into the task worktree; it is not committed.

## Comparator and policy

```bash
python3 -m unittest discover -s tools/research/tests -v
# exact originals for the probes, from Git (never from the repaired worktree):
git show c1dba86:tools/research/compare_artifacts.py > .../compare_artifacts-original.py
git show c1dba86:tools/research/policies/terrain-hierarchy-phase3a2b-replay.json > .../replay-policy-original.json
python3 research/reports/phase3b4a544/verification-scripts/run_aud543_probes.py \
  --repo . \
  --original-comparator-blob c1dba86:tools/research/compare_artifacts.py \
  --original-policy-blob c1dba86:tools/research/policies/terrain-hierarchy-phase3a2b-replay.json \
  --new-comparator tools/research/compare_artifacts.py \
  --new-policy tools/research/policies/terrain-hierarchy-phase3a2b-replay.json \
  --manifest research/reports/phase3b4a543/raw/comparisons/candidate-source-identity.json \
  --out research/reports/phase3b4a544/raw/probes
```

## Replay revalidation (retained 5.4.3 trees)

```bash
python3 tools/research/compare_artifacts.py \
  --reference  ~/.codex/worktrees/phase3b4a543/work/runs/full-ref \
  --candidate  ~/.codex/worktrees/phase3b4a543/work/runs/full-cand \
  --policy tools/research/policies/terrain-hierarchy-phase3a2b-replay.json \
  --out research/reports/phase3b4a544/raw/comparisons/replay-full.json \
  --expected-reference-revision c948725a517ba3476d31c5811de8da7b3aa8bfa8 \
  --expected-candidate-revision c1dba860f053918bcc9868ce5473b16d41ec2417 \
  --expected-reference-tree 61af670dbe05eb1a3f6f07927400cac017fbbc90 \
  --expected-candidate-tree eca24db0214da0a3fce59d885a556d3b64693a60 \
  --expected-reference-source-manifest-sha256 91f2178229f337aad4dc65aeaf7aefa6121dd25fc18abd6217b1f1d4303f8e04 \
  --expected-candidate-source-manifest-sha256 a9d3857412e7a105be81bfb6a7be5c10f9df17d8d853efa6902aced973434974
# the same command on runs/gzip-ref / runs/gzip-cand writes replay-gzip.json
```

## D-infinity and Legacy (carried evidence verification)

```bash
gzip -dc dinf-rawbit-observations.txt.gz | shasum -a 256
python3 research/reports/phase3b4a544/verification-scripts/dinf_verify_observations.py \
  <decompressed> --json research/reports/phase3b4a544/raw/observations-dinf-verify.json
python3 research/reports/phase3b4a544/verification-scripts/dinf_controls.py <decompressed> <out.json>
xz -dc research/reports/phase3b4a51/raw/legacy/legacy-observations-identical-historical-and-candidate.txt.xz | shasum -a 256
```

## Phase 2B characterization

```bash
# six inputs and generator manifest (regenerated at 1790b30):
shasum -a 256 evaluation-seeds.csv hydrology-validation.csv basin-metrics.csv \
  lake-metrics.csv depression-metrics.csv river-network-metrics.csv manifest.json
# compatibility outputs from both sides:
shasum -a 256 runs/compat-ref/phase-2b-e-d8-compatibility.csv runs/compat-cand/phase-2b-e-d8-compatibility.csv
```

## Gates

```bash
zsh research/reports/phase3b4a544/verification-scripts/run_final_gates_544.sh
```

The script runs the seven Detekt scopes with `--rerun-tasks --continue`, the full
functional suite plus Android debug/release compilation, `architectureCheck`, the
three Python self-test suites, the root `check`, and a JUnit inventory from actual
XML. Logs and exits are under `raw/logs/`, JUnit inventories under `raw/junit/`.
The Android SDK location was missing in the fresh worktree during the first attempt
(`local.properties`), so affected scopes were rerun after providing it; exact exits
are recorded in the gate summary and final report.

## Packaging

```bash
python3 tools/research/build_evidence_manifest.py --report-dir research/reports/phase3b4a544 \
  --implementation-commit <impl SHA> --verdict <verdict> --write
python3 research/reports/phase3b4a544/verification-scripts/package_evidence_544.py \
  research/reports/phase3b4a544 ~/Desktop/rpg_dev rpg-architecture-phase3b4a544-compact
```

The ZIP contains the payload plus `manifest.json` and `manifest.sha256`; the
manifest counts exclude those two records. The `.zip.sha256` and
`.delivery-receipt.json` are written next to the archive and verified against it.
