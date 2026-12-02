# Experimental L2 Chunk Contract

`ExperimentalChunkGenerator.generate(ChunkKey)` creates an immutable geographic baseline on demand. The snapshot contains stable spatial identity, clipped bounds, source regions, component capabilities, source regional statuses, sample spacing and dimensions, detached original/conditioned elevation arrays, water crossing identities, and a content revision fingerprint.

`ChunkSpatialIdentity` is based on schema version, world identity, generation configuration identity, and integer chunk key. `ChunkContentRevision` is separate and includes algorithm version, source regional revisions/statuses, and a deterministic SHA-256 fingerprint. The contract contains no renderer resources, entities, collision, navigation, persistence, or simulation state.

The generator is intentionally experimental: the initial configuration is 250 m chunks with 250 m sample spacing. It does not stream or pre-generate an entire region. Sampling is absolute-coordinate based; source qualification is copied forward without seam repair.
