# Remaining debt

After this continuation (final scoped counters are in `static-analysis-before-after.md`):

- 20 Detekt findings remain in `TerrainHierarchyPhase3A2bReplay.kt` (CR-050…CR-069), deferred unchanged to Phase 3B.4a.5.4.2.
- 7 findings remain in the Rendering module, unchanged by lineage.
- Phase 2B compatibility runner: `BLOCKED_INPUT` (no genuine 200-seed Phase 2B archive; no bounded mode).
- `spatialStreamingBenchmark`, `terrainRendererMicrobenchmark`: NOT_RUN (unchanged runners; performance qualification deferred to 3B.4a.6).
- `terrainHierarchyPhase3A2` lake-region mode, `terrainRegionalPartitionQualification` full qualification mode: not run (optional modes; documented).
- Renderer qualification (3B.4a.5.5) and final performance qualification (3B.4a.6) remain out of scope.
- No push performed; owner decides publication.
