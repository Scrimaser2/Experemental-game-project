# Architecture test evidence

The root architectureCheck passed executable ARCH-002/016/017, ARCH-019 and ARCH-022 checks.

The new :lwjgl3:terrainRendererArchitectureCheck uses JDK jdeps over compiled classes. It verifies:
- TerrainViewerScreen has no LibGDX Mesh or concrete GPU manager/adapter dependency; services come from TerrainViewerCompositionRoot.
- CpuTerrainMeshScheduler has no lwjgl3 dependency.
- TerrainGpuResourceManager and generic TerrainMeshLifecycle have no LibGDX dependency.
- TerrainRenderer has no research tooling dependency.
- The enumerated renderer class graph, including runtime activation, HUD snapshot, HUD renderer and performance monitor, is acyclic.
- A compiled TerrainMeshAllocationFixture referencing Mesh and a two-class cycle fixture are both detected by the analyzers.

This is strong scoped evidence for the enumerated classes, not proof for every package rule in the repository. Additions outside the explicit class set require updating the gate.
