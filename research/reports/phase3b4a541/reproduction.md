# Reproduction

## Environment

- macOS (darwin), Gradle wrapper 9.5.1, project Kotlin 2.3.21, Detekt 2.0.0-alpha.3,
  JDK 21 toolchain (Gradle-selected), Python 3.14 for verification tools.
- Toolchain unchanged from the repository configuration; no baseline/suppression/exclusion change.

## Independent reference

```bash
git worktree add --detach <BASE>/rpg-541-ref 1790b300858d51d7b436705a968cd926c2b4e78c
git worktree add --detach <BASE>/rpg-541-partial 551c6b73a373e7601d4db76140ba4af946c44fca
```

Run each revision in its own worktree with equivalent toolchain and isolated output directories.

## TerrainResearch comparison (example)

```bash
# reference worktree
./gradlew :core:terrainResearch --no-daemon --console plain \
  -PresearchArgs="--id=terrain-research-541-qualification --seeds=24301,285101,229668 --png=true --out=<BASE>/ref-terrain"
# candidate worktree
./gradlew :core:terrainResearch --no-daemon --console plain \
  -PresearchArgs="--id=terrain-research-541-qualification --seeds=24301,285101,229668 --png=true --out=<BASE>/cand-terrain"
python3 tools/research/compare_artifacts.py --reference <BASE>/ref-terrain --candidate <BASE>/cand-terrain \
  --policy tools/research/policies/terrain-research.json --out <BASE>/cmp-terrain.json
```

The exact command per family is recorded in `research-execution-matrix.csv` and in
`raw/logs/` (each log names its task, options and exit status).

## Authentic generated inputs for Flow

Flow needs the Phase 2B seed list and baseline compatibility CSV. They were produced by the
actual historical runners with original parameters:

```bash
# baseline v6 terrain metrics (owner-tree relative build dir in each worktree)
./gradlew :core:terrainResearch -PresearchArgs="--id=terrain-baseline-v6-final --seeds=24301,285101 --png=false --out=build/terrain-research/terrain-baseline-v6-final"
./gradlew :core:terrainNoiseResearch -PresearchArgs="--id=noise-541-full --seeds=24301,285101 --pilot=false --png=false --out=<BASE>/ref-noise-full2"
mkdir -p core/build/terrain-research/noise-phase-2b
cp <BASE>/ref-noise-full2/evaluation-seeds.csv <BASE>/ref-noise-full2/noise-baseline-compatibility.csv core/build/terrain-research/noise-phase-2b/
```

## Asset tasks (native libGDX)

The repository research runtime lacks the desktop GDX natives; they are injected only for
verification:

```bash
tools/research/stage_assets.sh <worktree> <BASE>/ref-assets
./gradlew --init-script tools/research/asset-args.init.gradle \
  -PresearchExtraArgs="<BASE>/ref-assets/assets/sprites" :research:generateTerrainAtlas --no-daemon --console plain
./gradlew --init-script tools/research/asset-args.init.gradle \
  -PresearchExtraArgs="<BASE>/ref-assets" :research:terrainAssetDiagnostics --no-daemon --console plain
```

No build file is modified by the init script.

## Gates

```bash
./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test \
  :android:compileDebugKotlin :android:compileReleaseKotlin --rerun-tasks --continue --no-daemon --console plain
./gradlew architectureCheck --rerun-tasks --continue --no-daemon --console plain
./gradlew :core:detektMain :core:detektResearch :core:detekt :research:detekt :rendering:detekt :lwjgl3:detekt :android:detekt \
  --rerun-tasks --continue --no-daemon --console plain
./gradlew check --continue --no-daemon --console plain
python3 -m unittest discover -s tools/architecture/tests -v
python3 -m unittest discover -s benchmarks/tests -v
python3 -m unittest discover -s tools/research/tests -v
```

Raw XML and logs are preserved under `raw/`.
