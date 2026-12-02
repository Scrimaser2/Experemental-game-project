# Focused Acceptance Matrix

| Case | Fixture | Verdict | Result |
|---|---|---|---|
| A | Seed 24301, region (10,19), lake-free | PASS | Neighbors, four-corner agreement, exact/shared edges, 250/25/5/60/1 m spacing, partial edge, no lakes, fingerprints, mutation isolation, cache eviction/regeneration. |
| B | Seed 285101, region (11,16), spatial river transit | PASS | Stable crossing ID, exact absolute coordinate, endpoint regions, direction, reported annual volume, qualification scope, repeat identity/content, unqualified route continuity. |
| C | Seed 285101, region (12,16), adaptive routing | BLOCKED_BY_SOURCE_LIMITATION | Provider status PASS, but adaptive nodes=0, route vertices=0, typed routes=0. Existing benchmark dependency-closure inputs are unavailable through the bounded runtime provider. Adapter reports only source-supplied data. |
| D | Seed 24301, regions (10,19)/(11,19) | BLOCKED_BY_SOURCE_LIMITATION | Boundary coordinate and sample match; west PASS, east UNSATISFIED_CONSTRAINTS, no common crossing IDs. Physical regional seam not qualified. |
| E | Seed 24301, lake 46, region (9,14) | PASS | Positive-area chunk filtering and canonical lake identity; shoreline/bathymetry unsupported; chunk unsuitable for gameplay. |
| F | Seed 229668, region (13,18) | PASS | UNSATISFIED_CONSTRAINTS and component state propagate to L2; chunk unsuitable. |

Acceptance is partial because Cases C and D remain blocked. No scenario is NOT_RUN.
