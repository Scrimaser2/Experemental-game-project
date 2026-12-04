# Thread ownership

- Streaming and CPU mesh work run through bounded worker systems using immutable captured inputs.
- CPU scheduler close marks the scheduler closed, invalidates/clears pending publication, requests interruption without blocking the render thread, and exposes worker termination observation. Non-interruptible work may finish later but cannot republish.
- GPU manager calls are guarded by a graphics-thread assertion supplied by the desktop composition site. LibGDX allocation/upload/disposal remain in the adapter/owner path.
- Bootstrap is asynchronous; late runtime results after screen disposal are closed by the application callback. Full latch-controlled bootstrap race coverage is still missing.
