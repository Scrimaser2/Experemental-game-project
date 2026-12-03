# Renderer resource lifecycle

## Implemented ownership

The desktop application/render thread owns LibGDX shader, SpriteBatch, BitmapFont, ShapeRenderer and GPU Mesh resources. The current screen creates/uploads/disposes GPU meshes. `TerrainViewerRuntime` owns `ChunkStreamingManager` and `CpuTerrainMeshScheduler`; closing it closes streaming and then interrupts/clears CPU mesh work. A late bootstrap result is closed before use if bootstrap has already been cancelled. A late result posted to the graphics thread is closed when the screen is disposed.

## CPU request and publication path

```text
render thread captures immutable snapshot + surface + epoch
  -> bounded single CPU worker
  -> bounded completion queue (worker backpressure when full)
  -> render thread bounded upload queue
  -> GPU budget admission
  -> Mesh upload
  -> resource map publication
  -> scheduler release
```

The scheduler keeps request identity and reserved maximum CPU bytes until the render thread publishes or discards the result. Stale epochs and deactivated chunk requests are discarded. Queued stale work can be cancelled. Completion publication does not ignore a failed queue offer.

## LOD replacement and remaining gap

Admission counts the replacement as a swap and protects the prior resource while space is sought. On inability to admit, the new result remains queued and the old resource stays available. After a successful GPU upload, the old LOD is disposed and the new resource is installed. A GPU upload exception disposes the candidate and releases the CPU request.

GPU state still uses a screen-owned map and upload queue rather than one resource-owner component and authoritative lifecycle state machine. Capacity for CPU reservations, queues, GPU mesh count and estimated bytes is bounded, but a full stress campaign for oscillating LODs, upload failures and disposal was not executed. This is partial implementation, not complete lifecycle acceptance.
