# Resource lifecycle checkpoint

CPU scheduling uses `CpuTerrainMeshScheduler`: requests are deduplicated until caller release, queue/completion storage is bounded, outstanding byte estimates are reserved, worker inputs capture snapshot and surface, and closed schedulers do not publish late results. A non-interruptible worker may outlive close; termination is observable, not assumed.

GPU handles are owned by `TerrainGpuResourceManager`. It reserves count and estimated bytes before calling the device, includes resident plus candidate overlap, can evict caller-approved inactive entries, and returns `ADMITTED`, `DEFERRED`, `PERMANENTLY_INADMISSIBLE`, or `FAILED`. The LibGDX adapter owns Mesh creation, vertex/index upload and partial allocation cleanup. Replacement upload failure retains the old valid LOD in the tested case. Default budget remains 128 handles / 64 MiB estimated bytes and default per-frame upload settings remain 2 / 2 ms.

Limits: estimates are not driver memory measurements; full failure taxonomy, disposal failure matrix, all transition scenarios and integrated edge-case coverage for R02–R18 remains incomplete; R01 stationary bootstrap load is now exercised end-to-end. Desktop screen still coordinates request epochs and upload queue lifecycle. See test XML/evidence in this package and acceptance matrix.
