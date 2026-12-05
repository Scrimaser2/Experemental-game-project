# R01–R18 lifecycle coverage

Statuses distinguish direct deterministic coverage from related but incomplete component evidence.

| ID | Scenario | Evidence | Status |
|---|---|---|---|
| R01 | Stationary initial load after delayed bootstrap | End-to-end bootstrap test holds runtime creation, performs updates with no runtime, publishes stationary camera interest after readiness, and observes the first active chunk without movement. | Pass |
| R02 | Duplicate mesh requests | CpuTerrainMeshScheduler keeps equivalent requests deduplicated until release. | Pass |
| R03 | Completion queue saturation | Scheduler test fills a one-entry completion queue and verifies bounded backpressure retains both results. | Pass |
| R04 | GPU upload queue saturation | FairTerrainUploadQueue test rejects overflow explicitly and retains deferred work. | Pass |
| R05 | GPU count-budget exhaustion | Fake device verifies admission defers at configured count budget. | Pass |
| R06 | GPU estimated-byte exhaustion | Oversized resource rejected and byte reservation released on upload failure. | Pass |
| R07 | Temporary LOD replacement overlap | Fake device observes resident plus reserved high-water at allocation and checks count/estimated bytes; if a one-handle budget cannot fit overlap, the old visible resource remains and replacement is deferred. | Pass |
| R08 | Failed GPU resource creation | Fake device throws; manager returns FAILED and releases reservation. A typed failure suite separately distinguishes invalid data, recoverable upload, permanent resource and unavailable graphics context; context failure blocks subsequent device calls. | Pass |
| R09 | Failed vertex/index upload | The exact buffer uploader used by the LibGDX device is exercised with independently failing vertex and index targets; both dispose exactly once, cleanup failures are suppressed, and a fatal graphics error still cleans up before propagating. The adapter rejects malformed buffers and classifies a missing GL context before allocation. | Pass |
| R10 | Rapid LOD oscillation | Graphics-free TerrainMeshLifecycle test switches NEAR→MEDIUM→FAR→NEAR and asserts one current resource with stable world identity. A separate latch-controlled invalid-build test proves the bounded retry limit survives chunk deactivate/reactivate. | Pass |
| R11 | Rapid observer movement | Deterministic 101-position movement sequence crosses 10 chunk boundaries, publishes each center once, and deduplicates all within-chunk updates. | Pass |
| R12 | Teleport with queued obsolete work | Latch-controlled lifecycle test changes epoch while old build is blocked, then asserts only FAR current candidate becomes resident. | Pass |
| R13 | Late CPU result after shutdown | Non-interruptible scheduler build completes after close and cannot publish; queued work is cancelled, running work retains its byte reservation until exit, fatal worker errors are surfaced, and termination is explicitly observed. | Pass |
| R14 | Runtime replacement | Production runtime activation invalidates interest, installs and republishes into the replacement streaming runtime, then closes the previous runtime; the integration test verifies the same chunk is published to the new runtime and old workers terminate. | Pass |
| R15 | Repeated disposal | GPU owner close idempotence and scheduler close idempotence are tested. | Pass |
| R16 | Deferred admission without starvation | Lifecycle integration test defers the first fake GPU admission, admits its peer in the same frame, then admits the deferred request next frame and releases all CPU reservations. | Pass |
| R17 | Exactly-once resource release | Repeated retire/close tests assert a handle is closed once; failed disposal is recorded, not retried on each frame, and blocks further allocations until the manager is recreated. | Pass |
| R18 | Non-default resource and spatial configuration | GPU count/byte limits and spatial chunk size are configurable and exercised with alternate values. | Pass |

These tests prove only the transitions named in each row. They do not establish graphics-driver correctness. Graphical evidence is partial: genuine screenshots show resident terrain, movement/LOD and restricted-source states, but CUA could not bind the LWJGL window to verify every interaction directly.
