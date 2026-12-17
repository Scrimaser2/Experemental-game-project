# Compatibility provenance verification (inherited stale path)

## Confirmed defect

`TerrainPhase2BCompatibilityResearch` writes `implementationHash` in its manifest by reading

```
core/src/main/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2BCompatibilityResearch.kt
```

but the class has always lived in

```
core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2BCompatibilityResearch.kt
```

Present identically at `1790b30` and `551c6b7` (inherited, not introduced by 5.4). The obsolete
path does not exist (`Phase2FAnchorLifetimeTest.compatibility provenance reads the actual research source path`),
so the historical manifest hash could not describe the code that produced the rows.

## Correction

The provenance input now resolves the actual research source file. No dummy file was created
in the obsolete path, no research code was copied into production, and no unrelated digest was
substituted. The historical numerical contract (`VARIANT`, checks, tolerances, row format) is
unchanged.

## Qualification status

- The scientific rows produced before the historical error are preserved: the correction
  changes only the manifest `implementationHash` input.
- Authentic input: the runner requires a 200-seed Phase 2B archive
  (`core/build/terrain-research/noise-phase-2b/{evaluation-seeds.csv, hydrology-validation.csv,
  basin-metrics.csv, lake-metrics.csv, depression-metrics.csv, river-network-metrics.csv}`).
  This archive is **not present** in the owner tree or local artifacts, and the runner has no
  bounded mode (hard `seeds.size == 200` requirement), so a full 200-seed campaign would be
  required to regenerate it. `BLOCKED_INPUT` recorded; the path logic is tested independently.
