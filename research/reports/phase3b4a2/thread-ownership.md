# Thread ownership

- Streaming and CPU mesh work run through bounded worker systems using immutable captured inputs.
- CpuTerrainMeshScheduler close marks the scheduler closed, cancels queued work, drains completed publication, and requests interruption without blocking the render thread. A running task keeps its CPU byte reservation until it exits; fatal errors are surfaced through the worker failure handler and release their reservation. Worker termination is observable and never assumed.
- TerrainMeshLifecycle only coordinates CPU results and generic GPU resource ports; it has no LibGDX classes and is exercised with a fake handle/device.
- TerrainViewerCompositionRoot is created on the graphics-context thread and injects GPU services. The manager asserts all allocation/residency/retirement/disposal calls stay on that thread; LibGDX Mesh operations are in LibGdxTerrainGpuDevice.
- Bootstrap late results after screen disposal are closed. Latch-controlled tests cover delayed success, disposal before late completion and initialization failure. Combined observer-motion/runtime-replacement races remain partial.
