# Thread Ownership

- Provider regional generation: the existing single streaming materializer worker; provider serializes its generation/cache state.
- Provider telemetry: immutable `RegionCacheStatistics` snapshots published through `AtomicReference`; stale by at most the last in-progress operation and read without its generation lock.
- Streaming lifecycle: serialized by the manager monitor. Manager statistics consume only the last worker-published provider telemetry and never call provider telemetry while holding that monitor.
- CPU terrain mesh build: one dedicated daemon worker; immutable CPU result is returned through a bounded queue.
- LibGDX `Mesh` create/update/render/dispose and all GL calls: application/render thread.
- Shutdown: `close()` initiates cancellation and returns promptly; `awaitTermination()` is an explicit non-render-thread wait. A noninterruptible source call can remain alive until the call itself returns; `shutdownNow()` is not treated as proof of termination.
