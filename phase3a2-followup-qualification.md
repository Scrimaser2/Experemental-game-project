# Phase 3A.2 follow-up qualification

Date: 2026-11-24

The pilot now accepts explicit resolution, region size, seed list, and lake-region inclusion parameters. Commands and raw outputs are under `build/terrain-research/phase3a2-*`.

| Run | Regions evaluated | PASS | Unsupported / unsatisfied | Notes |
| --- | ---: | ---: | ---: | --- |
| 125 m cells, 16 km regions, original five seeds | 10 | 2 | 8 topology embedding | Maximum conditioning among evaluated regions: 97.54 m. |
| 250 m cells, 32 km regions, original five seeds | 9 | 0 | 6 topology embedding, 3 unsatisfied constraints | One seed had no eligible adjacent pair; conditioning reached 185.78 m. |
| 250 m cells, 16 km regions, 20 seeds | 39 | 15 | 18 topology embedding, 6 unsatisfied constraints | One seed had only one region in an eligible adjacent pair. Seeds were the original five plus 100001–100015. |
| Lake-inclusive selection, 250 m cells, 16 km regions, original five seeds | 10 | 1 | 4 lake cases, 5 topology embedding | Confirms the current lake exclusion in real regional generation. |

The original ten regions were replayed at 125 m and in the 20-seed run. Their topology statuses remain 2 PASS and 8 `UNSUPPORTED_TOPOLOGY_EMBEDDING`. The passing 125 m regions had outgoing-port discrepancy below 1.11e-6 m³/year. For passing regions in the 20-seed run, the maximum discrepancy was below 7.24e-7 m³/year.

The failures are structural, not water-balance errors. Transit through an intermediate region still lacks a spatial transit-port route. At 32 km, three regions also exceeded the existing 100 m conditioning cap and returned `UNSATISFIED_CONSTRAINTS`; the cap was not raised. Lake-bearing regions are now exercised and explicitly return `UNSUPPORTED_LAKE_CASE` where selected, but the lake refinement itself remains unsupported.

The complete core test suite passed after the runner and reporting changes. No production defaults were changed. The original Phase 3A.2 acceptance instruction prohibits promoting the research resolver, and the expanded runs still contain unsupported and unsatisfied cases, so production remains on the legacy 175×175 resolver.

## Raw outputs

- `build/terrain-research/phase3a2-125m/qualification-report.md`
- `build/terrain-research/phase3a2-32km/qualification-report.md`
- `build/terrain-research/phase3a2-20-seed/qualification-report.md`
- `build/terrain-research/phase3a2-lake-inventory/qualification-report.md`
