# Phase 3A.2c qualification

## Result

The conflict-aware regional router and bounded conditioning are implemented and replayed at 16 km / 250 m with 12 m / 4 m terrain detail. Production terrain and defaults remain unchanged.

The ten original regional qualification cases all pass. All three previously reported conditioning failures now pass using bounded mixed fill/breach conditioning, with maximum absolute hydrological surface deltas below 100 m. Four requested transit conflicts pass after deterministic alternative routing. The two outgoing ports in seed 229668, region (20,16), now use distinct boundary-adjacent child cells and conserve their routed source volumes independently.

The original nine transfer chains have 23 passing regional rows, three existing unsupported lake rows, and one remaining unsupported raster topology row. The full 14-transfer diagnostic replay has 31 PASS rows, eight lake rows, and one topology row. This is not a full qualification PASS.

## Implementation

- Added bounded terrain-aware D8 path search. Candidate paths respect authoritative destinations, local source ownership, imported flows, terminals, active cells, existing mandatory receivers, refined elevation, and the conditioned parent elevation reference.
- Added a deterministic reroute pass bounded to four predecessor paths. A successful reroute rebuilds and revalidates all previously accepted transit paths.
- Compatible source confluences are allowed only when their authoritative destination matches the transit outlet. Unrelated runoff remains protected.
- Physical crossings receive distinct raster boundary cells when the snap collides. Each connector retains its canonical crossing ID and exact crossing coordinate; the ledger records the selected child center and connector distance.
- Added a bounded mixed fill/breach alternative on the already selected acyclic D8 forest. It preserves every receiver edge and source destination, enforces a 1 cm downhill drop, and finds the smallest maximum absolute elevation adjustment. A candidate is selected only when it improves the fill-only maximum and stays within the existing 100 m cap.
- Original refined terrain, conditioned hydrology terrain, and signed conditioning deltas remain separate. No gameplay terrain or production resolver was changed.
- Exported `spatial-port-ledger.csv` with 212 canonical crossing rows, exact coordinates, adjacent regions, connector geometry, expected and actual flow, source provenance, destination, resolved path, and validation status. All 212 rows are measured and PASS. Outgoing source provenance has 91 measured records and no `NOT_MEASURED`/`FLOW_AND_TOPOLOGY_MEASURED` contradictions.

## Focused replay

| Case | Result |
| --- | --- |
| Seed 24301, region (10,18), `raster:25279:25105` | PASS; independent port discrepancy 0 m³/year |
| Seed 24301, region (10,19), `raster:26505:26679` | PASS; independent port discrepancy 0 m³/year |
| Seed 31693, region (12,1), `raster:2896:2720` | PASS; independent port discrepancy 0 m³/year |
| Seed 285101, region (11,16), `raster:22487:22313` | PASS; independent port discrepancy 0 m³/year |
| Seed 229668, region (20,16), `raster:22560:22734` | PASS; discrepancy 1.86e-9 m³/year |
| Seed 229668, region (20,16), `raster:22735:22734` | PASS; discrepancy 2.79e-9 m³/year |

All four previously failing conditioning cases now pass with bounded mixed breach:

| Seed / region | Fill-only maximum | Selected maximum |
| --- | ---: | ---: |
| 24301 / (10,20) | 132.243 m | 66.122 m |
| 24301 / (9,20) | 152.258 m | 76.129 m |
| 285101 / (12,15) | 152.302 m | 76.151 m |
| 285101 / (11,15) | 183.371 m | 91.685 m |

The requested three cases originate from local catchment anchors in the ablation replay: removing anchors reduces selected maximum conditioning to 23.397 m (24301 / 10,20), 13.346 m (24301 / 9,20), and 11.429 m (285101 / 12,15), all below the 100 m limit. For 285101 / 12,15, removing mandatory corridors alone leaves 152.302 m, so the mandatory routes do not explain that failure. The added 285101 / 11,15 case also falls to 9.165 m without anchors. Its no-mandatory ablation was unavailable; the three specifically requested cases have usable anchor ablations. These are diagnostic ablations only; accepted routes retain all anchors and mandatory topology.

## Remaining unsupported topology

Seed 285101, region (12,16), transfer `raster:22495:22321` cannot be embedded at 250 m without capturing unrelated runoff. Its incoming port is child 128, whose local runoff is 26,007.232 m³/year from parent source 22496; that source's authoritative destination is child 4, while the transit route exits at child 2. All candidate connector cells within 375 m of the crossing are incompatible: children 128, 64, and 192 each carry local runoff routed to child 4. Child 128 also has 11,724,768.152 m³/year of imported transit flow. The router retains the authoritative destinations and reports `UNSUPPORTED_TOPOLOGY_EMBEDDING` with these cells and candidate reasons. The other unresolved rows are the existing lake cases; complex lake refinement remains out of scope.

## Validation

- `:core:test`: 153 tests, 0 failures, 0 skipped.
- Stage D, original five seeds / ten regions: 10/10 PASS; maximum regional residual 2.206e-6 m³/year.
- Original nine transfer chains: 23/27 regional rows PASS; three lake rows and one precise topology row remain unsupported.
- Full diagnostic replay: 40 region-transfer rows; deterministic across three region-generation orders; maximum accepted transfer discrepancy 2.384e-7 m³/year.
- 212/212 spatial port ledger rows PASS and measured; maximum connector length 368.136 m.
- No 125 m, 32 km, 20-seed, or 200-seed benchmarks were run.
