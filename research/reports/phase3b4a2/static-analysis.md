# Scoped static analysis

Baseline reported in the phase input: rendering 10 findings; lwjgl3 13; core 290; research 18; Android 0. The focused paired CPU benchmark was run on the same baseline and final tree; details are in performance-comparison.md.

Final targeted runs on the ending source state:

- `:rendering:detekt`: 7 findings remain in unrelated `MenuScreen.kt` and `generation/TileResolver.kt`. No terrain renderer findings were emitted.
- `:lwjgl3:detekt`: 4 findings remain in unrelated `StreamingDiagnosticLauncher.kt`. No terrain viewer, TerrainDebugHud, TerrainViewerPerformanceMonitor, lifecycle test, or telemetry test findings were emitted.
- `check`: rerun on final source state; failed at `:core:detekt` with 290 existing findings.
- `architectureCheck`: passed executable checks ARCH-002/016/017, ARCH-019, ARCH-022.

No rules, thresholds or suppressions were changed to obtain these results. The global failure is not renderer acceptance evidence.

- `:research:detekt`: 18 findings remain in existing `TerrainAtlasGenerator.kt` and `TerrainAssetDiagnostics.kt`; the new renderer benchmark runner emitted no findings.
