# TerrainResearch Baseline v6 status

The v6 collector changes are implemented with result schema 5, but a new 200-seed data baseline has **not** been generated in this environment. Existing v5 outputs remain at `core/build/terrain-research/terrain-baseline-v5` and were not modified.

## Why no result table is included

The available Gradle 9.5.1 distribution cannot initialize its macOS x86_64 native library (`Failed to load native library 'libnative-platform.dylib' for Mac OS X x86_64`). The wrapper invocation also stalled before producing build output. Therefore neither tests nor the v6 experiment have completed; no numerical v6 results or v5-to-v6 deltas are claimed here.

## Reproduction

After using a Gradle distribution compatible with the host architecture, run:

```bash
./gradlew :core:test
./gradlew :core:terrainResearch -PresearchArgs="--id=terrain-baseline-v6 --seeds=$(tail -n +2 core/build/terrain-research/terrain-baseline-v5/seeds.csv | cut -d, -f2 | paste -sd, -) --out=core/build/terrain-research/terrain-baseline-v6"
```

The seed argument must be the exact 200 seed values from v5, including 24301. The output path is new so v5 stays intact. Compare only unchanged fields directly; schema 5's renamed accumulated-runoff window column and route-based paired sinuosity have revised semantics. A v5/v6 numerical comparison remains outstanding until the experiment completes.

## Methodology changes

| Area | v5 | v6 | Reason |
| --- | --- | --- | --- |
| Window accumulation | Called discharge, averaged after segment coverage from the D8 path | Length weighted over the measured geometry's own subsegments; named accumulated runoff (m³/year) | Align geometry indices and units with HydrologyResolver's annual runoff volume |
| Paired sinuosity | Averages fixed 5/10/20 km windows separately on each geometry | Averages complete route sinuosity using shared D8 route endpoints | Compare the same source-to-outlet segment despite smoothing length changes |
| Implementation manifest | Configuration hashes only | Adds nullable Git state, JVM/Kotlin versions, and source hash | Distinguish configuration identity from available implementation identity |
| Raster slope description | Could be read as a central-difference measure | Documented as forward differences | Match the actual `x+1` and `y+1` formula without changing it |
