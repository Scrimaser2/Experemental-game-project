# Reproduction and verification

From the repository root:

```bash
./gradlew :rendering:test :lwjgl3:test --no-parallel --max-workers=1
./gradlew architectureCheck --no-parallel --max-workers=1
./gradlew :lwjgl3:terrainRendererArchitectureCheck --no-parallel --max-workers=1
./gradlew :rendering:detekt -x :core:detekt --no-parallel --max-workers=1
./gradlew :lwjgl3:detekt -x :rendering:detekt -x :core:detekt --no-parallel --max-workers=1
./gradlew architectureCheck check --no-parallel --max-workers=1
./gradlew :android:compileDebugKotlin --no-parallel --max-workers=1
./gradlew :lwjgl3:runTerrainViewer
./gradlew :research:terrainRendererMicrobenchmark -PrendererRevision=working-tree
```

Observed in the current implementation tree: rendering 20 tests pass; lwjgl3 13 pass. The scoped terrain jdeps gate passes ownership/direction/cycle checks and detects both Mesh and cycle negative fixtures. Root architectureCheck passes ARCH-002/016/017, ARCH-019 and ARCH-022. Scoped Detekt reports no terrain viewer findings but fails on existing unrelated findings; root check stops at core Detekt (290 findings). Android compileDebugKotlin passed. Graphical launch was attempted; the Mac was locked and GLFW failed in glfwGetMonitorPos with a null monitor before creating a window, so graphical acceptance is NOT_RUN and no screenshot exists. Unlock the Mac, rerun the documented command, and follow the manual procedure below.

For the paired measurements, the same benchmark task was run at baseline commit `d2d43a809760b3202f8097cddaf4ed2fca02d640` and the final tree with `rendererWarmups=10` and `rendererSamples=15`; see the checked-in raw CSVs and performance comparison. Expect high variance under a busy/translated JVM.

Manual graphical procedure: start viewer and wait stationary for terrain; cross several chunk boundaries; change altitude; exercise all three LODs; reverse rapidly; teleport; inspect restricted terrain and count/estimated-byte/queue HUD; close while work is pending. Record screenshots and machine/JVM details. Do not interpret absence of observation as a pass.
