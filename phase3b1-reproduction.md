# Reproduction

Focused streaming tests: `./gradlew :core:test --tests 'com.dungeonMaster.terrainresearch.ChunkStreamingTest' --no-daemon`

Full core suite: `./gradlew :core:test --no-daemon` (final result: 246/246 PASS).

Desktop diagnostic compilation: `./gradlew :lwjgl3:compileKotlin --no-daemon --offline` (exit status 0).

Opt-in desktop diagnostic: `./gradlew :lwjgl3:runStreamingDiagnostic`. The window process started and remained running after the lifecycle race fix until controlled shutdown. Pixel-level inspection and screenshot capture were not available, so visual acceptance remains partial.

The real integration fixture is `ChunkStreamingTest.real seed 24301 chunk materializes asynchronously in supported region`; it uses seed 24301, region (10,19), a 250 m chunk and 25 m sampling. No Phase 3A.4a replay or broad seed qualification is required.
