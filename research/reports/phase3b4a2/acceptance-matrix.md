# Phase 3B.4a.2 acceptance matrix

| Area | Status | Evidence / gap |
|---|---|---|
| Baseline revision and focused audit | Partial | Actual HEAD recorded; no complete pre-change renderer performance samples |
| Initial stationary interest after bootstrap | Pass | Tracker fix and 2 deterministic tests |
| Bootstrap disposal/failure/movement races | Not run | Dedicated lifecycle scenarios remain absent |
| CPU scheduler late publication after close | Pass | 2 latch-controlled shutdown test plus existing scheduler tests |
| GPU owner/device abstraction | Not implemented | Resource map and operations remain in screen |
| Strict count and estimated-byte overlap budgets | Not implemented | Baseline admission bug remains |
| Transactional LOD and failure recovery | Not implemented | No fake GPU device or replacement state machine |
| Upload queue fairness | Not implemented | Existing queue policy remains |
| Renderer/visibility/overlay/HUD decomposition | Not implemented | Screen remains 410 lines |
| Renderer-specific architecture checks/negative fixtures | Not implemented | Global architecture task only |
| Scoped Detekt cleanup | Not accepted | Baseline 10 findings; final renderer Detekt rerun still pending. Desktop Detekt reports 13 baseline findings. |
| Focused lifecycle tests | Partial | Scheduler and interest tests pass; R01–R18 matrix incomplete |
| Full scoped functional tests | Pending | Pass: rendering 12/12 and lwjgl3 5/5 |
| `architectureCheck` | Pass with limits | Final invocation emitted ARCH-002/016/017, 019, 022 passing output; matrix retains other gaps |
| Repository `check` | Fail | Final invocation stopped at `:core:detekt` with 290 existing findings |
| Android adapter compile | Pass | `:android:compileDebugKotlin` completed successfully |
| Performance comparison | Not run | Comparable baseline unavailable |
| Graphical acceptance | Not run | No graphical screenshots or runtime observation |
| Compact archive and separate exports | Pending | Must be assembled and verified |
