# Phase 3B.2 Acceptance Matrix

| Requirement | Status | Evidence |
|---|---|---|
| Baseline source revision identified | PASS | HEAD `a94a59f4210a98d2d388fb6529a57d438dbd8162` |
| Provider telemetry avoids generation lock on viewer thread | TESTED | Atomic published provider snapshot; controlled blocking telemetry regression |
| Required → prefetch releases active residency | TESTED | Reconciliation transitions to cached when no REQUIRED owner remains |
| Deferred required work progresses stationary | TESTED | Bounded deferred map refill; stationary required-set regression |
| Exact max-world-edge final chunk ownership | TESTED | Closed edge selects last partial chunk |
| Stable priority comparator | IMPLEMENTED | No wall-clock reads in comparator |
| Nonblocking close initiation | TESTED | Prompt close plus eventual controlled worker termination |
| CPU terrain meshes and three Render LODs | TESTED | `TerrainMeshBuilder`, NEAR/MEDIUM/FAR |
| Flat/slope/partial edge and deterministic mesh assertions | TESTED | Flat normals, slope, irregular intervals, invalid dimensions, repeated arrays |
| Mixed-LOD boundary compatibility | CPU TESTED; visual NOT RUN | All LODs retain identical canonical edge polylines; no elevation reconciliation |
| Camera-relative coordinates and frustum culling | IMPLEMENTED; desktop live loop executed | Viewer source and live render loop; screenshot unavailable |
| Bounded GPU upload/resource lifecycle | IMPLEMENTED; not repeatedly measured | One worker, bounded queues, two uploads/frame target, 128 residents |
| Interactive viewer compiles and runs | PASS | `:lwjgl3:runTerrainViewer` reached live loop after GLSL fix |
| Actual screenshots / visual acceptance | NOT RUN | Requires visible graphics session |
| Real scenarios A–F | INCOMPLETE | Existing B1 one-chunk real-provider result only; A–F need explicit runs |
| Full normal core suite | PASS | 256/256 on final source state |
| Production defaults/launcher unchanged | PASS BY DIFF REVIEW | New launcher is opt-in; production launcher untouched |

Current verdict: `PHASE_3B2_PARTIALLY_ACCEPTED` until the unverified mandatory items are resolved.
