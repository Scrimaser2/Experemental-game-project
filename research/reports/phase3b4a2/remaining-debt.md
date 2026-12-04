# Remaining phase debt

1. Extract CPU request/epoch/upload queue state from `TerrainViewerScreen` into a cohesive, independently testable lifecycle component; keep the screen and session from becoming a new God Object.
2. Add deterministic bootstrap tests for delayed/multiple updates, stationary observer, movement during startup, disposal, failure and late completion.
3. Complete GPU failure scenarios (vertex/index upload, publication, disposal, invalid data/context), repeated close, rapid LOD oscillation and no-starvation progress tests; distinguish recoverable and fatal failures.
4. Add renderer-scoped JVM dependency/ownership analysis and executable negative fixtures for screen Mesh allocation, forbidden dependency edges and scoped cycles.
5. Capture identical baseline/final performance runs with at least five samples where practical.
6. Run graphical smoke test and capture genuine screenshots where the environment permits.
7. Clear renderer-specific Detekt findings without changing thresholds: 7 in rendering `MenuScreen.kt`/`generation/TileResolver.kt`; 4 in desktop `StreamingDiagnosticLauncher.kt` (outside terrain viewer components).
8. Re-run Android compilation and required checks on the final committed tree. Full `check` remains blocked by 290 existing core Detekt findings.
