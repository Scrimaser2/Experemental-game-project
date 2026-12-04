# Remaining phase debt

1. Complete integrated R01–R18 lifecycle coverage. Component tests now cover duplicate requests, queue saturation, budget reservations, recoverable upload failure, LOD oscillation, teleport/stale epoch, late CPU completion, exact disposal and alternate spatial config. Remaining gaps include combined stationary bootstrap flow, high-frequency observer movement, distinct vertex/index failure injection, full runtime replacement, and admission-level no-starvation.
2. Extend the passing jdeps gate as new renderer components are added; current explicit production nodes are checked for ownership/direction and acyclicity, with Mesh and two-node cycle negative fixtures.
3. Capture identical baseline/final performance runs with at least five samples where practical, including CPU mesh construction, scheduler publication, surface queries, resource admission accounting and allocation volume.
4. Run graphical smoke test and capture genuine screenshots after the Mac is unlocked. Current attempt failed before window creation because GLFW received a null monitor on the locked Mac.
5. Rendering Detekt has 7 existing findings in MenuScreen/TileResolver; lwjgl3 has 4 in separate StreamingDiagnosticLauncher. The terrain viewer components have no findings.
6. Re-run required checks after any additional edits. Root check stops at 290 existing core Detekt findings; Android compile and architectureCheck passed in the latest focused invocation.
