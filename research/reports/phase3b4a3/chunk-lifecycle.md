# Chunk lifecycle

`ChunkStreamingEntry` in the manager's authoritative request map owns state, snapshot, failure, epoch, interest and queue timing. `ChunkInterestReconciler` transitions interest/residency; scheduler dispatch marks generation; `CompletionPublisher` validates identity and owns success/failure publication; cache policy handles inactive retention. Runtime session and request epoch prevent stale publication. Close is initiation; worker termination is separately observable. Detailed saturation and noninterruptible-worker scenarios remain partial in the acceptance matrix.
