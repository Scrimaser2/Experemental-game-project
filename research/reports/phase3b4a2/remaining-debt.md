# Remaining phase debt

1. Complete integrated R01–R18 lifecycle coverage. Component tests now cover duplicate requests, queue saturation, budget reservations, recoverable upload failure, LOD oscillation, teleport/stale epoch, late CPU completion, exact disposal and alternate spatial config. Remaining gaps include combined stationary bootstrap flow, high-frequency observer movement, distinct vertex/index failure injection, full runtime replacement, and admission-level no-starvation.
2. Extend the passing jdeps gate as new renderer components are added; current explicit production nodes are checked for ownership/direction and acyclicity, with Mesh and two-node cycle negative fixtures.
3. Rerun the noisy FAR mesh and scheduler-submit benchmarks in a quieter environment; GPU admission timing and true frame timing still require graphics instrumentation.
4. Run graphical smoke test and capture genuine screenshots after the Mac is unlocked. Current attempt failed before window creation because GLFW received a null monitor on the locked Mac.
5. Rendering Detekt has 7 existing findings in MenuScreen/TileResolver; lwjgl3 has 4 in separate StreamingDiagnosticLauncher. The terrain viewer components have no findings.
6. Resolve the 290 existing core Detekt findings before repository-wide `check` can pass. On this final source state, `architectureCheck`, focused rendering/lwjgl3 tests, and Android compile passed; `check` stopped at those existing core findings.
