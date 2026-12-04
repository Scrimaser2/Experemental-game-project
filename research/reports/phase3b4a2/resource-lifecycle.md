# Resource lifecycle status

CPU mesh jobs remain deduplicated by `TerrainMeshRequestKey` while outstanding. Worker inputs remain immutable values captured at `submit`. Completion publication now checks scheduler closure and cannot publish after close, even if the build function ignores interruption. `close()` remains non-blocking; termination can be observed through `workerTerminated()` or awaited with a caller-provided timeout.

GPU lifecycle remains screen-owned and is not accepted. The existing budget calculation still does not account for temporary old/new LOD overlap. No GPU fake-device lifecycle suite or resource admission reservation model has been added in this partial implementation.
