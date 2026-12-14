# Reproduction

All commands local; no CI/CD. Starting point for the candidate state is commit
`b13a292` (implementation) on `main` over starting HEAD `a0a2b89`.

```bash
# Mandatory architecture gates (includes the new logical package gate,
# its 15 Python unit tests and 12 compiled fixture scenarios)
./gradlew architectureCheck
./gradlew :core:spatialStreamingArchitectureCheck
./gradlew :lwjgl3:terrainRendererArchitectureCheck
./gradlew :core:deterministicKernelArchitectureCheck
./gradlew :core:headlessRuntimeQualification   # pinned payload/fingerprint + 2 negative controls
./gradlew :core:logicalDependencyArchitectureCheck

# Complete functional suite (final: 432 tests / 67 suites / 0 failures)
./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test \
  --rerun-tasks --continue --no-daemon --console plain
./gradlew :android:compileDebugKotlin
python3 -m unittest discover -s benchmarks/tests -v   # 26 tests
python3 -m unittest discover -s tools/architecture/tests -v  # 15 tests

# Differential extraction (from researchTest JUnit XML system-out)
# HYDROLOGY_STATE lines -> 18 lines, sha256 3f66bda915e8…bf41
# RG… lines -> 163 lines, sha256 0305a74f99a8…88af   (see raw/final/differential/)

# Static analysis (expected: fails only on inherited findings, counts unchanged)
./gradlew :core:detektMain :core:detektResearch :core:detekt \
  :research:detekt :rendering:detekt :lwjgl3:detekt :android:detekt --continue

# Root check (expected exit 1 solely from the 3 aggregate Detekt tasks)
./gradlew check --continue --console plain
git diff --check
```

Legacy cross-revision (method in `legacy-flow-cross-revision.md`): detached
worktree at `51c863a…`, copy `raw/legacy-harness/LegacyCrossRevisionHarnessTest.kt`
into `core/src/test/kotlin/com/dungeonMaster/terrainresearch/`, run
`./gradlew :core:test --tests "com.dungeonMaster.terrainresearch.LegacyCrossRevisionHarnessTest"`,
compare `core/legacy-cross-revision-output.txt` SHA-256
(`aadaa5d11144…7c121`) between the historical worktree and the candidate tree.

Baseline graph reproduction: `jdeps --multi-release base -verbose:class
-filter:none` over `core/build/classes/kotlin/main/**/*.class` (+ java/main) at
`a0a2b89` yields 617 classes and the 74/317 SCC edges in
`raw/baseline/jdeps-core-main.txt`; the analyzer command is documented in
`architecture-analyzer-implementation.md`.

Archive validation: the compact ZIP is checked with `unzip -t`, its
`manifest.json` paths/sizes/SHA-256 against payloads, and the companion
`.sha256` file against the ZIP bytes (see `manifest.json`).
