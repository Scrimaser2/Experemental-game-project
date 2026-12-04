# Reproduction

Repository baseline revision: `d2d43a809760b3202f8097cddaf4ed2fca02d640`.

Focused regression tests:

```bash
./gradlew :rendering:test --tests 'com.dungeonMaster.terrainresearch.CpuTerrainMeshSchedulerTest' :lwjgl3:test --tests 'com.dungeonMaster.lwjgl3.InterestPublicationTrackerTest' --no-parallel --max-workers=1
```

Required repository gates:

```bash
./gradlew architectureCheck
./gradlew check
```

Terrain viewer manual graphical procedure:

```bash
./gradlew :lwjgl3:runTerrainViewer
```

Leave the observer stationary and verify terrain appears; cross several chunk boundaries, change altitude, exercise NEAR/MEDIUM/FAR LOD, reverse direction rapidly, teleport, inspect restricted source visualization and displayed queue/resource budgets, then close during pending work. Capture genuine screenshots only when graphical observation is available.
