# Reproduction

Use the local Gradle 9.5.1 binary and cached dependencies because the wrapper/cache lock is outside the task write sandbox. All commands are offline; no remote CI or VPS execution was used.

```sh
/Users/redcollar/.gradle/wrapper/dists/gradle-9.5.1-bin/iq79hdu3mqx29lgffhp8bfmx/gradle-9.5.1/bin/gradle --offline --no-daemon --console=plain :core:researchTest --tests com.dungeonMaster.terrainresearch.HydrologyStateDifferentialCharacterizationTest --tests com.dungeonMaster.terrainresearch.RegionalLakeDifferentialCharacterizationTest

/Users/redcollar/.gradle/wrapper/dists/gradle-9.5.1-bin/iq79hdu3mqx29lgffhp8bfmx/gradle-9.5.1/bin/gradle :core:test :core:researchTest :rendering:test :lwjgl3:test --rerun-tasks --continue --no-daemon --console=plain

/Users/redcollar/.gradle/wrapper/dists/gradle-9.5.1-bin/iq79hdu3mqx29lgffhp8bfmx/gradle-9.5.1/bin/gradle --offline --no-daemon --console=plain architectureCheck

/Users/redcollar/.gradle/wrapper/dists/gradle-9.5.1-bin/iq79hdu3mqx29lgffhp8bfmx/gradle-9.5.1/bin/gradle --offline --no-daemon --console=plain :lwjgl3:terrainRendererArchitectureCheck :android:compileDebugKotlin

/Users/redcollar/.gradle/wrapper/dists/gradle-9.5.1-bin/iq79hdu3mqx29lgffhp8bfmx/gradle-9.5.1/bin/gradle --offline --no-daemon --no-parallel --max-workers=1 --console=plain --continue check

python3 -m unittest discover -s benchmarks/tests -v
```

Final full-suite test XML and hashes are preserved in `test-results/final-suite/complete-final-rerun/`; final global and regional differential outputs are in `characterization/final-current-source/`. Root check intentionally returns nonzero because Detekt findings remain; see [static-analysis.md](static-analysis.md). The report records the exact source checkpoint and evidence checksums separately.
