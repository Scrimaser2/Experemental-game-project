# Renderer architecture after (partial)

Implemented in this phase:

- `InterestPublicationTracker` records only after the submission callback returns, and can be invalidated when a runtime is installed.
- `TerrainViewerScreen.updateInterest()` does not update publication state while `manager` is null; installation invalidates state and submits the current observer interest.
- CPU scheduler completion publication is now a bounded polling offer guarded by the scheduler close state. A non-interruptible builder that returns after close cannot publish into the completion queue.
- The scheduler exposes worker termination state and a bounded await method.

Not yet implemented: thin screen/session composition, independent GPU manager/device adapter, strict overlap reservations, transactional LOD replacement, queue starvation policy, extracted renderer/visibility/HUD/telemetry components, and renderer-specific architecture fixtures.
