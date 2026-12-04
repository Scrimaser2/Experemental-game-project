# Graphical evidence

These are unmodified, owner-supplied screenshots of the actual Phase 3B.4a.2 Terrain Surface Viewer:

- `viewer-steady-resident-terrain.png`: Ready state; resident 81/128, estimated 2740 KiB / 64 MiB, visible 27, no pending CPU work.
- `viewer-movement-lod.png`: changed world/chunk coordinates, camera altitude, LOD counts, and resident GPU create/dispose counters.
- `viewer-teleport-loading.png`: reference terrain loading with one in-flight request and no currently visible chunks during the transition.
- `viewer-restricted-source.png`: restricted source rendering in purple; resident 97/128, estimated 3062 KiB / 64 MiB, visible 41, upload failures 0.

The Gradle viewer launch remained active during the smoke session and was closed with SIGINT (exit code 130). CUA could not bind to the native LWJGL window, and the screenshots were supplied by the user, so reverse-direction input and resource teardown at the exact in-flight moment were not independently observed. Graphical acceptance is therefore PARTIAL, not a complete pass.
