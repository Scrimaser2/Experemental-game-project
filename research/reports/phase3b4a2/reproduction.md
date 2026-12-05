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

Observed on final source: rendering 28 tests pass; lwjgl3 27 pass. The scoped terrain jdeps gate passes ownership/direction/cycle checks and detects both Mesh and cycle negative fixtures. Root architectureCheck passes ARCH-002/016/017, ARCH-019 and ARCH-022. Scoped Detekt reports no terrain viewer findings but fails on existing unrelated findings; root check stops at core Detekt (290 findings). Android compileDebugKotlin passed. The owner supplied genuine screenshots showing resident terrain, movement/LOD and altitude changes, restricted-source visualization, queue/budget counters, and a loading state with one in-flight request. A viewer launch remained active and was closed by SIGINT (exit 130). CUA could not expose the native LWJGL window; reverse-direction input and resource teardown at the exact in-flight moment remain unverified, so graphical acceptance is PARTIAL.

For the historical paired CPU measurements, the benchmark task was run twice each at baseline `d2d43a809760b3202f8097cddaf4ed2fca02d640` and the lifecycle-final tree, with `rendererWarmups=10` and `rendererSamples=15` per session (30 samples per metric). After removing per-triangle temporary arrays, three final-source sessions produced 45 samples per metric. A separate GPU admission comparison reused the same preallocated-key harness on pre-fix commit `36aada1d9e4aeb7208ab5ba68d1c863cec220590` and the final implementation, 15 samples per revision; raw files and dispersion are included. Expect high variance under a busy/translated JVM.

Manual graphical procedure: start viewer and wait stationary for terrain; cross several chunk boundaries; change altitude; exercise all three LODs; reverse rapidly; teleport; inspect restricted terrain and count/estimated-byte/queue HUD; close while work is pending. Record screenshots and machine/JVM details. Do not interpret absence of observation as a pass.
