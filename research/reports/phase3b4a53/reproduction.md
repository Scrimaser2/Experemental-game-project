# Reproduction - Phase 3B.4a.5.3

Local-only execution (no CI/remote build). Toolchain: Gradle wrapper 9.5.1, JDK toolchain
Eclipse Adoptium 21.0.6+7, Python 3. All commands from the repository root unless noted.
Working tree must start from `b16fdeb72e9c53bf800bb3f123fd1069336c1613` (plus this
subphase's commits listed in `baseline-revisions.md`); the unrelated untracked file under
`research/reports/phase3b4a3/` is preserved and ignored by the build.

## Baseline (starting revision)

```bash
./gradlew :core:detektMain --no-daemon --console plain            # 92 issues
./gradlew :core:test :core:researchTest --no-daemon --console plain
# extract HYDROLOGY_STATE| (expect 18, sha256 3f66bda9...) and RG_* (expect 163, sha256 0305a74f...)
# from core/build/test-results/researchTest/*.xml system-out, LF-terminated, emitted order
```

## Architecture analyzers (unit tests, no Gradle needed)

```bash
python3 -m unittest discover -s tools/architecture/tests -v       # 59 tests
python3 tools/architecture/internal_inventory.py \
  --root core/src/main/kotlin/com/dungeonMaster/geography \
  --root core/src/main/kotlin/com/dungeonMaster/generation \
  --root core/src/main/kotlin/com/dungeonMaster/spatial \
  --root core/src/main/kotlin/com/dungeonMaster/runtime/streaming \
  --root core/src/main/kotlin/com/dungeonMaster/runtime/terrain \
  --out /tmp/internal-inventory.json
```

## Final qualification (Checkpoint H)

```bash
./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test \
  :android:compileDebugKotlin :android:compileReleaseKotlin \
  --rerun-tasks --continue --no-daemon --console plain

./gradlew architectureCheck :core:logicalDependencyArchitectureCheck \
  :core:spatialStreamingArchitectureCheck :core:deterministicKernelArchitectureCheck \
  :core:internalApiArchitectureCheck :core:productionTestIsolationArchitectureCheck \
  :core:headlessRuntimeQualification :lwjgl3:terrainRendererArchitectureCheck \
  repositoryGraphArchitectureCheck moduleResolutionArchitectureCheck \
  --rerun-tasks --continue --no-daemon --console plain

./gradlew :core:detektMain :core:detektResearch :core:detekt \
  :research:detekt :rendering:detekt :lwjgl3:detekt :android:detekt \
  --rerun-tasks --continue --no-daemon --console plain

python3 -m unittest discover -s benchmarks/tests -v
./gradlew check --continue --no-daemon --console plain   # expected FAIL only on inherited non-main Detekt
git diff --check && git status --short
```

Clean standalone ARCH-012 proof (isolated worktree, fresh build directories):

```bash
git worktree add /private/tmp/rpg-arch012-clean HEAD
cd /private/tmp/rpg-arch012-clean
./gradlew :core:productionTestIsolationArchitectureCheck --no-daemon --console plain
```

Legacy candidate comparison: copy
`research/reports/phase3b4a51/raw/legacy-harness/LegacyCrossRevisionHarnessTest.kt`
(SHA-256 `c2f68f51...`) into `core/src/researchTest/kotlin/com/dungeonMaster/terrainresearch/`,
run `:core:researchTest --tests '...LegacyCrossRevisionHarnessTest'`, compare
`core/legacy-cross-revision-output.txt` byte-for-byte (`cmp`) with the decompressed
`research/reports/phase3b4a51/raw/legacy/legacy-observations-identical-historical-and-candidate.txt.xz`
(32,003,590 bytes, SHA-256 `aadaa5d1...`), then remove the copied harness and output.
Raw logs for every final command are retained under `raw/final/` in this report directory.
