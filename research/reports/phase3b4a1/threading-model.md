# Threading model

| Work | Owner thread | Mutable state rule |
|---|---|---|
| Desktop graphics resources, camera projection, viewer collection reconciliation, uploads and drawing | LibGDX render thread | Viewer maps and GPU resources are accessed on this thread. |
| World/provider/streaming bootstrap | Dedicated daemon bootstrap thread | Creates runtime dependencies, then publishes a completed runtime to the app thread. |
| Chunk materialization | `ChunkStreamingManager` worker | Manager owns in-flight results and synchronizes lifecycle transitions. |
| CPU terrain mesh build | One bounded scheduler worker | Receives an immutable chunk snapshot and a captured terrain surface; it does not read viewer collections. |
| CPU result publication | Scheduler worker to bounded blocking queue; render thread polls | Worker may wait for bounded capacity; render thread never blocks to publish. |

On deactivation, stale results are rejected by epoch and identity. Queued mesh tasks are removed when possible. On shutdown, bootstrap is interrupted, streaming is closed, mesh executor is interrupted and completion storage cleared, then graphics resources are disposed on the render thread. A runtime produced after bootstrap cancellation closes itself before publication.

Tests cover scheduler deduplication through release, completion queue saturation without result loss, and CPU byte-budget rejection. Tests do not yet deterministically exercise surface removal, world replacement, disposal during a running mesh build, GPU upload failure, or rapid movement stress. Those requested cases remain unverified.
