# Phase 3B.4a.2 acceptance matrix

| Acceptance area | Status | Evidence / remaining work |
|---|---|---|
| Actual baseline revision and audit | Pass | Baseline is `d2d43a809760b3202f8097cddaf4ed2fca02d640`; task reference differs. |
| Initial interest after delayed runtime; stationary observer | Pass | `InterestPublicationTracker` publishes only after successful submission and invalidates on runtime activation; 2 focused tests. |
| Bootstrap delay, stationary-ready, failure, disposal and late completion | Pass for tested lifecycle | 3 latch-controlled tests cover delayed success, disposed late completion/close and initialization failure; observer movement and multiple-update end-to-end cases remain untested. |
| CPU scheduler bounded queues, deduplication, immutable captures, late close | Pass | 4 scheduler tests including bounded completion handoff and non-interruptible late result. |
| Independent GPU owner/device abstraction | Pass | `TerrainGpuResourceManager` in rendering; LibGDX adapter in lwjgl3. |
| Strict count and estimated-byte reservation at candidate allocation | Pass | Fake adapter observes peak resident+reserved counts/bytes; replacement fallback test. Bytes are estimates. |
| Transactional replacement and candidate upload failure retains old resource | Pass for tested path | Replacement succeeds; recoverable candidate creation failure retains old resource and releases reservation. Disposal/publication failure matrix incomplete. |
| Retry/failure retention | Partial | Desktop limits recoverable upload attempts to 3; invalid data/context and fatal/recoverable taxonomy not exhaustively tested. |
| Upload fairness and bounded saturation | Partial | Deferred results rotate to queue tail with bounded per-frame attempt count; no dedicated full progress/fairness scenario. |
| Terrain renderer, overlay, surface registry, HUD/config extraction | Pass | Extracted components; screen no longer allocates/disposes terrain Mesh. |
| Screen / CPU lifecycle ownership extraction | Pass with advisory line target outstanding | CPU generations, LOD request construction, completion reconciliation and upload fairness moved to TerrainMeshLifecycle; screen reduced 410 → 218 lines, still above advisory 50–100 target. |
| Renderer-specific JVM architecture checks and negative fixtures | Not run | General module architecture checks exist; scoped rules/fixtures are not implemented. |
| Scoped Detekt | Partial | New terrain viewer components have no findings. Rendering has 7 existing unrelated findings; lwjgl3 has 4 in StreamingDiagnosticLauncher. |
| Focused functional tests | Pass | Rendering 17/17; lwjgl3 8/8 (includes 3 bootstrap race tests). |
| `architectureCheck` | Pass with scope limits | ARCH-002/016/017, ARCH-019, ARCH-022 passed. Does not establish all repository rules. |
| Full `check` | Fail, existing debt | Stops at `:core:detekt` with 290 findings. |
| Android compile | Pass | `:android:compileDebugKotlin` passed in the final focused invocation; SDK emitted XML compatibility warning. |
| Comparable performance baseline and final samples | Not run | No valid paired measurements; see performance comparison. |
| Actual graphical smoke test and screenshots | Not run (environment blocked) | Launch attempted; Mac was locked and GLFW failed in glfwGetMonitorPos with a null monitor before window creation. No screenshots. Manual procedure recorded. |
| Compact package, integrity, separate exports | Pass | 53 KB archive; unzip integrity passed; previous archive preserved as r1; requested separate exports updated. |
