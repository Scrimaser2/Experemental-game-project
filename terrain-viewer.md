# Terrain Viewer

Run with `./gradlew :lwjgl3:runTerrainViewer`. It is an opt-in entry point; the production launcher and Phase 3B.1 diagnostic remain unchanged. The viewer uses seed 24301, the actual runtime provider, and `ChunkStreamingManager` snapshots.

Controls: WASD/arrows move, `+/-` adjust camera altitude, Q/E yaw, R/F pitch, 1 returns to the supported baseline area, 2 moves to the known regional boundary area, 3 moves near the closed world edge, and 4 moves to a world corner. HUD reports geographic and renderer counts, frame timing, LODs, culling, and memory estimates. Conditioned elevation is visualized by a simple diagnostic tint; restricted chunks are violet. River crossings, full qualification markers, and all requested overlays are not fully represented yet.

The application was launched on the available macOS desktop and remained in the LibGDX render loop after shader compatibility correction. Computer-use inventory did not expose the Java window for direct visual inspection or screenshot capture. Therefore actual rendering execution is verified at startup level, but visual acceptance and screenshots remain NOT RUN.
