# Regional generator after

The generator now delegates boundary normalization, source allocation, regional ledger calculation, physical qualification, result publication, and regional lake graph assembly to dedicated `regionalstage` classes. The public `RegionalTerrainResult` field contract and numeric execution order are retained.

Final generator file: 2,425 physical lines. `generate()`: cognitive 1,123, cyclomatic 787, 1,483 Detekt LOC. The generator is still the owner of the coupled routing/repair/shoreline workflow and is not yet a high-level-only orchestrator. Extracted source is included under `source/regionalstage/` in the compact review archive.
