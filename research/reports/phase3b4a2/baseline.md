# Phase 3B.4a.2 focused baseline

- Actual repository HEAD before changes: `d2d43a809760b3202f8097cddaf4ed2fca02d640` (not the prompt's reference commit `82fca66c1e72f596e8a1d10b4e6b30cdecc9e198`).
- Initial working tree was clean.
- Focused baseline command: `./gradlew :rendering:test :lwjgl3:test :rendering:detekt :lwjgl3:detekt --no-parallel --max-workers=1`.
- Rendering Detekt reports the expected 10 baseline findings and fails the task. The reported findings include existing `MenuScreen`, `TileResolver`, and `TerrainMeshBuilder` complexity/length findings. The build stopped at `:rendering:detekt`; the desktop Detekt task did not run in that invocation.
- Baseline test result files are from the preceding Phase 3B.4a.1 run and report the earlier 199-test suite; a clean focused test-only baseline was not obtained before production edits because the combined baseline task failed at Detekt.
- `TerrainViewerLauncher.kt` is 410 lines and owns bootstrap integration, spatial interest, mesh scheduling, GPU allocation/upload/disposal and budget checks, terrain drawing, overlays, and HUD/telemetry.
- GPU resources are currently held in a screen-owned `LinkedHashMap`; upload candidates are allocated before replacement disposal. Admission checks replacement-adjusted counts and bytes, so it does not reserve temporary overlap.
- GPU defaults in the screen are 128 resources, 64 MiB estimated bytes, two uploads per frame, and a 2 ms upload target. CPU worker/completion queues are 63/32 and outstanding CPU mesh reservation is 64 MiB.
- Gradle project direction is `rendering -> core`; `lwjgl3 -> rendering` and `core`; no graph changes were made.
- Graphical baseline was unavailable and no graphical measurements or screenshots were fabricated.
- Focused mesh-build, render-coordination, GPU accounting, and surface-query allocation distributions were not recorded before edits; comparable before/after performance evidence is therefore unavailable.
