# Phase 3B.4a.2 acceptance matrix

| Acceptance area | Status | Evidence / remaining work |
|---|---|---|
| Actual baseline revision and audit | Pass | Baseline is `d2d43a809760b3202f8097cddaf4ed2fca02d640`; task reference differs. |
| Initial interest after delayed runtime; stationary observer | Pass | Latch-controlled bootstrap integration publishes initial camera interest after runtime readiness and observes the first active chunk while stationary. |
| Bootstrap delay, stationary-ready, failure, disposal and late completion | Pass for tested lifecycle | 3 latch-controlled tests cover delayed success, disposed late completion/close and initialization failure; observer movement and multiple-update end-to-end cases remain untested. |
| CPU scheduler bounded queues, deduplication, immutable captures, late close | Pass | 4 scheduler tests including bounded completion handoff and non-interruptible late result. |
| Independent GPU owner/device abstraction | Pass | `TerrainGpuResourceManager` in rendering; LibGDX adapter in lwjgl3. |
| Strict count and estimated-byte reservation at candidate allocation | Pass | Fake adapter observes peak resident+reserved counts/bytes; replacement fallback test. Bytes are estimates. |
| Transactional replacement and candidate upload failure retains old resource | Pass for tested path | Replacement succeeds; recoverable candidate creation failure retains old resource and releases reservation. Disposal/publication failure matrix incomplete. |
| Retry/failure retention | Partial | Desktop limits recoverable upload attempts to 3; invalid data/context and fatal/recoverable taxonomy not exhaustively tested. |
| Upload fairness and bounded saturation | Pass for queue policy | FairTerrainUploadQueue rejects overflow and rotates deferred work behind peers; lifecycle limits attempts to the frame-start queue size. Integrated admission progress under a saturated real budget remains partial. |
| Terrain renderer, overlay, surface registry, HUD/config extraction | Pass | Extracted components; screen no longer allocates/disposes terrain Mesh. |
| Screen / CPU lifecycle ownership extraction | Pass with advisory line target outstanding | CPU generations, LOD request construction, completion reconciliation and upload fairness moved to TerrainMeshLifecycle; screen reduced 410 → 213 lines, still above advisory 50–100 target. |
| Renderer-specific JVM dependency checks, cycles and negative fixtures | Pass for enumerated subsystem | jdeps checks screen composition/Mesh isolation, framework-free GPU policy/lifecycle, scheduler desktop direction, renderer research isolation and acyclic enumerated class graph; Mesh and two-node cycle fixtures are both detected. Other unlisted ownership edges remain outside this gate. |
| Scoped Detekt | Partial | New terrain viewer components have no findings. Rendering has 7 existing unrelated findings; lwjgl3 has 4 in StreamingDiagnosticLauncher. |
| Focused functional tests | Pass | Rendering 20/20; lwjgl3 15/15, including stationary bootstrap-to-active-chunk integration, lifecycle LOD/teleport, and spatial-interest tests. |
| `architectureCheck` | Pass with scope limits | ARCH-002/016/017, ARCH-019, ARCH-022 passed. Does not establish all repository rules. |
| Full `check` | Fail, existing debt | Stops at `:core:detekt` with 290 findings. |
| Android compile | Pass | `:android:compileDebugKotlin` passed in the final focused invocation; SDK emitted XML compatibility warning. |
| Comparable performance baseline and final samples | Partial | Paired 15-sample CPU microbenchmarks recorded on baseline and final tree; noisy mixed medians, with FAR mesh and scheduler submit needing a quieter rerun. No GPU/frame timing. |
| Actual graphical smoke test and screenshots | Partial | Owner-supplied genuine screenshots show ready terrain, changed coordinates/LOD/altitude, restricted-source rendering, queue/residency/estimated-byte counters, and a teleport/loading frame with one in-flight request. Viewer launch remained active and was closed with SIGINT (exit 130); CUA could not bind the LWJGL window, so reverse-direction controls and exact in-flight teardown were not independently observed. |
| Compact package, integrity, separate exports | Pass | Current archive is 83,370 bytes; 60 manifest checksums verified and ZIP test passed. Previous compact archives are preserved; separate report exports are refreshed. |
