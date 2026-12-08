# Buffer ownership

| Buffer | Allocation / owner | Mutation and transfer |
|---|---|---|
| Parent and original elevation arrays | `RegionalElevationFieldBuilder` allocates; `RegionalTerrainGenerator.generate` takes ownership of result fields | Row-major writes during construction; transferred without copying into `RegionalTerrainResult`. |
| Regional precipitation, losses, runoff and parent mappings | Still allocated/owned inside `RegionalTerrainGenerator.generate` | Mutable through source allocation and accounting; selected arrays/maps are published through result assembly. |
| Drainage/conditioning arrays | Owned by `RegionalDrainageResult` producers | Read by validations and then exposed through result; unchanged. |
| Snapshot original/conditioned elevations | `ExperimentalChunkSnapshot` copies input arrays into private arrays | Immutable after publication; getters return copies. Input construction record is not retained. |
| Streaming cached/resident/completed snapshot references | `ChunkStreamingManager` lifecycle map, LRU, and completion queue | Shared references deduplicated by identity for estimates; close clears manager-owned references. |

No retained heap or allocation profiler was used. Estimated byte accounting is not a measurement of JVM object layout.
