# Reproduction

## Source state

- Repository: `Scrimaser2/Experemental-game-project`.
- Verification working tree: `/Users/redcollar/Desktop/rpg`.
- Production source: `3a353d3c30d59e4b4f032f7037a88db8f93410b2` (unchanged).
- Test commit: `f3168e7f0bfa0fd0ef3b3a2805c6dc8948028826`.
- Historical baseline worktree: `/Users/redcollar/.codex/worktrees/phase3b4a421-baseline/rpg` at `51c863afd9d615b351a029a9a544373602c4ffbe`.
- Toolchain: local Gradle 9.5.1, JDK 21 (Eclipse Temurin), cached dependencies, offline, no daemon.

No production diff was produced. `git diff -- core/src/main` is empty; the task commit contains only the six test files.

## Focused contract run

```bash
GRADLE=/Users/redcollar/.gradle/wrapper/dists/gradle-9.5.1-bin/iq79hdu3mqx29lgffhp8bfmx/gradle-9.5.1/bin/gradle
$GRADLE --offline --no-daemon --console=plain :core:test \
  --tests 'com.dungeonMaster.terrainresearch.GlobalBasinCascadeContractTest' \
  --tests 'com.dungeonMaster.terrainresearch.EffectiveHydrologyOrderingAndSpatialTest' \
  --tests 'com.dungeonMaster.terrainresearch.RegionalDrainageContractTest' \
  --tests 'com.dungeonMaster.terrainresearch.RegionalPartitionContractTest' \
  --tests 'com.dungeonMaster.terrainresearch.RegionalOrchestrationEvidenceContractTest' \
  --tests 'com.dungeonMaster.terrainresearch.GlobalHydrologyRetainedContractTest'
```

## Complete functional suites

```bash
$GRADLE --offline --no-daemon --console=plain \
  :core:test :core:researchTest :rendering:test :lwjgl3:test \
  --rerun-tasks --continue
```

The XML is copied to `test-results/final-suite/` and hashed with:

```bash
shasum -a 256 core-test/*.xml core-researchTest/*.xml rendering-test/*.xml lwjgl3-test/*.xml
```

## Architecture and platform gates

```bash
$GRADLE --offline --no-daemon --console=plain architectureCheck
$GRADLE --offline --no-daemon --console=plain :lwjgl3:terrainRendererArchitectureCheck
$GRADLE --offline --no-daemon --console=plain :android:compileDebugKotlin
```

## Static analysis and root check

```bash
$GRADLE --offline --no-daemon --console=plain :core:detektMain
$GRADLE --offline --no-daemon --console=plain :core:detekt
$GRADLE --offline --no-daemon --console=plain :research:detekt
$GRADLE --offline --no-daemon --console=plain :rendering:detekt
$GRADLE --offline --no-daemon --console=plain :lwjgl3:detekt
$GRADLE --offline --no-daemon --no-parallel --max-workers=1 --console=plain --continue check
```

Detekt tasks are expected to fail on inherited findings. The root check is preserved with its exact exit code in `architecture-tests/check-result.txt`; no threshold, suppression or baseline was changed.

## Benchmark infrastructure

```bash
python3 -m unittest discover -s benchmarks/tests -v
```

## Evidence handling

Each Gradle run replaces the module `build/test-results` directories. XML was copied into `test-results/final-suite/` immediately after the complete run, then hashed into `xml-sha256.txt`. Extracted differential output was hashed in `characterization/final-current-source/sha256.txt`. The external archive manifest hashes every published evidence file.
