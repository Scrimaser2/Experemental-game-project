# Phase 3A.3 executable fixture matrix

Every fixture below is asserted by the core JUnit suite. The names identify the executable test method and source file; aggregate test counts are not used as a substitute for this mapping.

| # | Required case | Executable assertion |
|---:|---|---|
| 1 | Lake contained in one region | `a fully flooded lake parent remains contained in its one regional footprint` — `RegionalLakeContractTest` |
| 2 | Fractional wet parent with independent land/lake budgets | `fractional parent water area is conserved on fixed L1 grid`; `land and lake water terms conserve independently`; `child allocation conserves four water terms separately` — `RegionalLakeContractTest` |
| 3 | Lake spans two neighbors | `one logical lake footprint conserves across two neighboring regions` — `RegionalLakeContractTest` |
| 4 | Lake meets a four-region corner | `one authoritative flooded cell conserves across a four region corner` — `RegionalLakeContractTest` |
| 5 | Disconnected pieces retain one lake identity | `disconnected fragments retain one logical lake identity` — `RegionalLakeContractTest` |
| 6 | Nearby independent lakes | `nearby independent lakes retain independent footprint identities` — `RegionalLakeContractTest` |
| 7 | Narrow dry barrier between lakes | `independent lake shorelines preserve a narrow dry barrier` — `RegionalLakeContractTest` |
| 8 | Local adaptive shoreline refinement | `shoreline rasterizer accounts fractional subcell area without rounding it away`; `fine overlay conserves source budgets and keeps connector identities independent` — `RegionalLakeContractTest`, `AdaptiveRegionalRefinementTest` |
| 9 | Coarse-to-fine transition | `coarse to fine and fine to coarse transitions use physical adjacency` — `AdaptiveRegionalRefinementTest` |
| 10 | Fine-to-coarse transition | `coarse to fine and fine to coarse transitions use physical adjacency` — `AdaptiveRegionalRefinementTest` |
| 11 | Multiple river tributaries enter one lake | `two lake cascade conserves multiple tributaries through the authoritative outlet` — `RegionalLakeContractTest` |
| 12 | Imported transit enters its authoritative lake | `imported regional transit reaches the authoritative lake through typed shoreline inflow` — `RegionalLakeContractTest` |
| 13 | Authoritative spillway | `logical lake graph supports separate inflow and spillway edges`; `spillway profile must descend from the authoritative lake surface` — `RegionalLakeContractTest` |
| 14 | Spillway crosses region boundary | `authoritative spillway may cross a regional boundary as one typed physical edge` — `RegionalLakeContractTest` |
| 15 | Terminal lake has no outlet | `authoritative terminal lake remains valid without an outlet`; `logical terminal lake rejects an unauthorized spillway` — `RegionalLakeContractTest` |
| 16 | Authoritative lake-to-lake cascade | `two lake cascade conserves multiple tributaries through the authoritative outlet` — `RegionalLakeContractTest` |
| 17 | Independent precipitation and loss terms conserve | `land and lake water terms conserve independently`; `child allocation conserves four water terms separately` — `RegionalLakeContractTest` |
| 18 | Stitched multiregion drainage conserves transit and discharge | `stitched three region graph conserves transit and terminal discharge` — `AdaptiveRegionalRefinementTest` |
| 19 | Generation input order is deterministic | `lake footprint and shoreline output do not depend on parent input order`; regional replay also compares route hashes across three generated region orders — `RegionalLakeContractTest`, focused replay |
| 20 | Inconsistent fragment lake levels rejected | `regional fragment validator identifies inconsistent lake levels` — `RegionalLakeContractTest` |
| 21 | Duplicate lake physical source cannot be allocated twice | `regional lake fragments reject duplicate physical ownership and flooded fractions` — `RegionalLakeContractTest` |
| 22 | Duplicate accounting/spatial transfer IDs rejected | `regional lake contract rejects duplicated accounting and physical crossing IDs` — `RegionalLakeContractTest` |
| 23 | Unauthorized secondary spillway rejected | `logical terminal lake rejects an unauthorized spillway` — `RegionalLakeContractTest` |
| 24 | River bypass of authoritative lake rejected | `logical lake graph detects outlet mismatch and river bypass` — `RegionalLakeContractTest` |
| 25 | Invalid outlet elevation profile rejected | `spillway profile must descend from the authoritative lake surface` — `RegionalLakeContractTest` |
| 26 | Logical lake cycle rejected | `logical lake graph rejects lake cascade cycle`; parent-route cycle tests — `RegionalLakeContractTest` |
| 27 | Incompatible shoreline fragments rejected | `neighboring shoreline geometry stitches edge masks and rejects incompatible lake identity` — `RegionalLakeContractTest` |
| 28 | Conditioning beyond 100 m rejected | `conditioning limit violation stays unsatisfied and reports the raise`; fine connector bound fixtures — `RegionalDrainageResolverTest`, `AdaptiveRegionalRefinementTest` |

The targeted replay adds generated evidence for the eight Phase 3A.2d lake rows, their auxiliary regions, stitched masks, source-reconstructed lake outputs, and cross-region elevations. The full replay and regional fragment ledger are required in addition to these component fixtures; fixture PASS alone does not qualify the complete L1 lake catchments.
