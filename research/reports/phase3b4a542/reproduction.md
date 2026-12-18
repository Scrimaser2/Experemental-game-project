# Reproduction

## Environment

- macOS (darwin), Gradle wrapper 9.5.1, project Kotlin 2.3.21, Detekt 2.0.0-alpha.3,
  JDK 21 toolchain (Gradle-selected), Python 3.14 for verification tools.
- Detekt configuration is unchanged:
  `docs/architecture/detekt.yml` SHA-256
  `2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79`.
- Start revision `c948725a517ba3476d31c5811de8da7b3aa8bfa8`; implementation revision
  `ecc5450edcc535036b8da28114f05ba15a59538d`. No push was performed.

## Reference and candidate Replay runs

The Replay needs no external input files. Its corpus is source-defined in `ReplayOptions`.
Run the reference and candidate from isolated trees (worktrees or separate checkouts) with
task-owned output directories under the ignored `research/build/artifacts/` tree.

```bash
# Full default corpus (all 14 source-defined cases)
./gradlew :core:terrainHierarchyPhase3A2bReplay --no-daemon --console plain \
  -PresearchArgs="research/build/artifacts/phase3b4a542/<reference-or-candidate>-full"

# Single lake-bearing case from the corpus
./gradlew :core:terrainHierarchyPhase3A2bReplay --no-daemon --console plain \
  -PresearchArgs="research/build/artifacts/phase3b4a542/<reference-or-candidate>-single 24301:27905:28079"

# Compressed streamed-CSV mode
./gradlew :core:terrainHierarchyPhase3A2bReplay --no-daemon --console plain \
  -PcompressedResearchArtifacts=true \
  -PresearchArgs="research/build/artifacts/phase3b4a542/<reference-or-candidate>-gzip 24301:27905:28079"
```

Compare complete trees with the predeclared Replay policy:

```bash
python3 tools/research/compare_artifacts.py \
  --reference <reference-output> --candidate <candidate-output> \
  --policy tools/research/policies/terrain-hierarchy-phase3a2b-replay.json \
  --out <receipt.json>
# Exit 0 = equivalent, 1 = mismatch, 2 = error.
```

Only these source-defined telemetry columns are volatile:
`phase-performance.csv: elapsed_ms, heap_used_bytes`;
`generation-dependency-metrics.csv: dependency_closure_ms`;
`qualification-checkpoints.csv: source_revision`.
A comparator run over copies of the same tree is not a differential run.

## Static analysis (all seven scopes, unfiltered)

```bash
./gradlew :core:detektMain :core:detektResearch :core:detekt :research:detekt \
  :rendering:detekt :lwjgl3:detekt :android:detekt \
  --rerun-tasks --continue --no-daemon --console plain
```

Expected: core main/research/aggregate, standalone research, lwjgl3 and android zero;
rendering exactly the seven inherited identities. The command exits 1 only for rendering.

## Functional tests and Android compilation

```bash
./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test \
  :android:compileDebugKotlin :android:compileReleaseKotlin \
  --rerun-tasks --continue --no-daemon --console plain
```

## Architecture and root gates (clean worktree)

The owner's tree contains unrelated untracked entries (`worklogs/` and a copied report) that
are preserved and can contaminate ARCH-022. Run the gates in a clean detached worktree of the
implementation commit:

```bash
git worktree add --detach <clean-tree> ecc5450edcc535036b8da28114f05ba15a59538d
cp local.properties <clean-tree>/local.properties  # ignored SDK setup file; architecture tasks read sdk.dir from it
export ANDROID_HOME="$HOME/Library/Android/sdk"
cd <clean-tree>
./gradlew architectureCheck --rerun-tasks --continue --no-daemon --console plain
./gradlew check --continue --no-daemon --console plain
```

## Tooling self-tests

```bash
python3 -m unittest discover -s tools/architecture/tests -v
python3 -m unittest discover -s benchmarks/tests -v
python3 -m unittest discover -s tools/research/tests -v
python3 research/reports/phase3b4a542/raw/comparisons/replay_negative_controls.py
```

## Evidence archive

After the report directory is final, build the manifest and compact archive:

```bash
python3 tools/research/build_evidence_manifest.py \
  --report-dir research/reports/phase3b4a542 \
  --implementation-commit ecc5450edcc535036b8da28114f05ba15a59538d --write
python3 tools/research/build_evidence_manifest.py \
  --report-dir research/reports/phase3b4a542 --verify research/reports/phase3b4a542/manifest.json
```

The external 217-file Replay trees (7,767,699,046 reference bytes; sorted-tree digest in
`raw/comparisons/baseline-full-inventory.json`) are intentionally outside the compact archive
and are reproducible with the commands above. Their per-file inventory, regeneration command,
inputs and revision are recorded in `replay-differential-characterization.md`.
