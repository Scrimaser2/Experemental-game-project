# Experimental Streaming Configuration

The production world-generation defaults are unchanged. `ExperimentalChunkGenerator` uses 250 m chunks and 25 m nearest-cell samples. `ChunkStreamingManager` defaults to active radius 2, prefetch radius 3, 64 active and 64 prefetch candidates, 128 queued requests, one provider-safe worker, 128 cached snapshots, estimated 128 MiB retention, and up to four completions or 2 ms publication work per update. Diagnostic seed is 24301. These values are experimental starting limits.
