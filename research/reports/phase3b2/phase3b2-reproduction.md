# Phase 3B.2 Reproduction

- Target regression tests: `./gradlew :core:test --tests 'com.dungeonMaster.terrainresearch.ChunkStreamingTest' --tests 'com.dungeonMaster.terrainresearch.TerrainMeshBuilderTest' --no-daemon`
- Desktop Kotlin compile: `./gradlew :lwjgl3:compileKotlin --no-daemon`
- Viewer: `./gradlew :lwjgl3:runTerrainViewer --no-daemon`
- Full core suite: `./gradlew :core:test --no-daemon`
- Desktop compile: `./gradlew :lwjgl3:compileKotlin --no-daemon`
- Combined final verification: `./gradlew :core:test :lwjgl3:compileKotlin --no-daemon`

Viewer runs on macOS with the existing task's `-XstartOnFirstThread` flag. No historical Phase 3A.4a replay or broad seed qualification is required or included.
