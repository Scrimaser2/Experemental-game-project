# Scoped static analysis

Baseline reported in the phase input: rendering 10 findings; lwjgl3 13; core 290; research 18; Android 0. This checkpoint does not contain a full measured before/after rerun on identical source revisions.

Final targeted runs:

- `:rendering:detekt`: 7 findings remain in unrelated `MenuScreen.kt` and `generation/TileResolver.kt`. No terrain renderer findings were emitted.
- `:lwjgl3:detekt`: 4 findings remain in unrelated `StreamingDiagnosticLauncher.kt`. No terrain viewer component findings were emitted.
- `check`: failed at `:core:detekt` with 290 existing findings; downstream tasks did not run in that invocation.
- `architectureCheck`: passed executable checks ARCH-002/016/017, ARCH-019, ARCH-022.

No rules, thresholds or suppressions were changed to obtain these results. The global failure is not renderer acceptance evidence.
