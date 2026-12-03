# GPU Resource Lifecycle

CPU build queue: one worker, at most 32 finished results plus at most 32 upload entries. GPU uploads: at most two per frame and nominally 2 ms total; driver calls can exceed the time target. Resident LibGDX meshes: at most 128. Equivalent requests deduplicate by chunk, source fingerprint, and Render LOD. A result is accepted only while the matching chunk/LOD/fingerprint remains requested. LOD replacement disposes the old mesh on the render thread. Screen disposal initiates stream shutdown, cancels mesh worker tasks, and disposes resident meshes on the graphics thread.

GPU buffer estimates count primitive vertex and index payload bytes and do not include driver allocation overhead. Real driver creation/upload/disposal timings and leak checks are not yet instrumented by integration tests. These lifecycle statements are implemented but require repeated runtime movement/disposal acceptance before PASS.
