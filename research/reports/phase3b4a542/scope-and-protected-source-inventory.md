# Scope and protected-source inventory

## Changed scope (research-only)

- Modified: `core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt`
- Added research production files (25) under the same package:
  `ReplayArtifacts`, `ReplayComponentHashes`, `ReplayContractHash`, `ReplayCrossElevationExports`,
  `ReplayCsv`, `ReplayDriver`, `ReplayGraphPaths`, `ReplayHashes`, `ReplayLakeBalanceExports`,
  `ReplayLakeBoundaryExports`, `ReplayLakeContractExports`, `ReplayLakeGeometryExports`,
  `ReplayLakeGraphScope`, `ReplayLakeMeasurement`, `ReplayLakeSpillwayExports`,
  `ReplayLakeSubcellExports`, `ReplayMapArtifacts`, `ReplayNetworkComponentHashes`,
  `ReplayOptions`, `ReplayProvenance`, `ReplayRegionExports`, `ReplaySeedRun`,
  `ReplayShorelineStitcher`, `ReplayTerrainGeneration`, `ReplayTransferRun`.
- Added research test: `core/src/researchTest/kotlin/.../ReplayDecompositionCharacterizationTest.kt`.
- Added evidence: `research/reports/phase3b4a542/`.

No production source set, rendering, lwjgl3, Android, assets, architecture configuration, build
script, Detekt configuration or existing fixture was changed.

## Protected trees (unchanged, `git status` clean)

Deterministic sorted-tree digests over all files (path + SHA-256 of each file, then SHA-256 of the
sorted manifest):

| Tree | Files | Tree SHA-256 |
|---|---:|---|
| `core/src/main` | 127 | `98a5e68ea874790f988d06cffc3d5e837d748a119c478595128a26f14d65ecf3` |
| `rendering/src/main` | 14 | `bb01c74550bc7a0251db4e200723b6c8f2defe81706ed3afc43be41a071cc6ba` |
| `lwjgl3/src/main` | 26 | `375b0a30a46dae9931011b26d261459d07d6d053af0f32c74fd29fd115a91fed` |
| `android/src/main` | 1 | `7287731ee6c4587ba8dbf05420d1d9a6996525bc60cb53c6e3a751583e24bd5c` |
| `assets` | 17 | `6047053582bac35ec3daad66539dec0460faf7e017e8b8eb7ec4222553f07153` |
| `docs/architecture` | 6 | `a69205b347b0b7065545c4f4e867ade00a1134a51927cb13dae3dfbc38863562` |

`docs/architecture/detekt.yml` remains
`2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79`.

## Source-set isolation

All new production code is in the `research` source set (`core/src/research/kotlin`). Tests are
in `researchTest`. Nothing was moved into an unanalyzed source set: `:core:detektResearch`
analyzes the whole research source set and reports zero findings on every file, including the
new collaborators.
