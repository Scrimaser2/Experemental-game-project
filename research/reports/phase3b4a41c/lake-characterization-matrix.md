# LK01–LK32 characterization matrix

| ID | Executed component / evidence | Fixture and asserted evidence | Mode / outcome |
|---|---|---|---|
| LK01 | `RegionalLakeGeometryPreparation`; empty branch test and lake-free benchmark | Empty fine grid; lake-free generated region | Direct + integrated, PASS |
| LK02 | `RegionalLakeFootprintRefiner`; existing contract tests | Fractional area conservation and regional clipping | Kernel/integrated, PARTIAL at orchestration boundary |
| LK03 | `RegionalLakeGeometryPreparation`; RG04 bounded field hashes | Lake surface/overlay aggregate hash stable | Integrated aggregate, PARTIAL |
| LK04 | `RegionalLakeTerminalPreparationStage` | Same logical identity mapped by sorted owned parents | Direct, PASS |
| LK05 | `RegionalLakeTerminalPreparationStage` | Distinct logical IDs colliding on child; no terminal mutation | Direct, PASS |
| LK06 | `RegionalLakeSpillwayPreparation` | Import amount couples route/terminal/expected/lake maps | Direct, PASS |
| LK07 | `RegionalLakeSpillwayPreparation` | Foreign outlet throws; local terminal spillway is skipped | Direct, PASS |
| LK08 | `RegionalLakeCascadePreparation` | Canonical first and last crossing positions | Direct, PASS |
| LK09 | `RegionalLakeCascadePreparation` | Duplicate transfer claim throws | Direct, PASS |
| LK10 | `RegionalLakeSpillwayPreparation` | Crossing volume tolerance and `#crossing:0` ID | Direct, PASS |
| LK11 | `RegionalLakeRoutingDestinationIntegration` | Expected terminal/zone/parent/logical destination mutation | Direct, PASS |
| LK12 | `RegionalLakeSpillwayFeedback` | Balanced measured overflow imported; returned drainage includes it | Controlled direct, PASS |
| LK13 | `RegionalLakeSpillwayFeedback` | Nonfinite, negative and invalid-overflow cases | Not exercised, NOT_RUN |
| LK14 | `RegionalLakeSpillwayFeedback` | Balance mismatch has no imported volume; precheck terminal observation persists | Controlled direct, PASS |
| LK15 | `RegionalLakeSpillwayFeedback` | Incompatible outlet source-ownership branch | Not exercised, NOT_RUN |
| LK16 | `RegionalLakeSpillwayFeedback` | Re-resolved accumulation includes newly imported overflow | Controlled direct, PASS; no invocation counter |
| LK17 | `RegionalLakeSpillwayFeedback` | Multiple lakes with first partial mutation and later conflict | Not exercised, NOT_RUN |
| LK18 | `RegionalLakeFlowEvidenceBuilder` | Cascade crossing appears as port outflow without double-counted lake terminal | Direct, PASS |
| LK19 | `RegionalLakeWaterBalance` | Import duplication removed and lake terminal excluded | Direct, PASS |
| LK20 | Shoreline construction and existing lake integration | Wet coverage, flooded area, contour and independent flood result | Direct + integrated, PASS |
| LK21 | Footprint/rasterizer/flood kernels | Fractional selection and area; full independent error bound cases absent | Kernel/direct, PARTIAL |
| LK22 | `RegionalLakeBathymetryReconciliation` | 50 m hydrology + 40.01 m bed correction remains under 100 m | Direct, PASS |
| LK23 | `RegionalLakeBathymetryReconciliation` | Same fixture with 150 m hydrology correction reports >100 m | Direct, PASS |
| LK24 | `RegionalLakeBathymetryReconciliation` | Dry reconciliation and zero-correction skip branch | Direct, PASS |
| LK25 | Bathymetry reconciliation + kernel contract | Shared effective displacement is bounded by configured max | Direct, PASS |
| LK26 | Shoreline constructor and reconciliation | Independent flood measurement present before and after audit | Direct, PASS |
| LK27 | Graph assembly / contract tests | Deterministic lake/port identity and edges | Existing direct + integration, PARTIAL |
| LK28 | `RegionalLakeGraphValidator` contract tests | Invalid cycles, outlet mismatch, bypass, unauthorized spillway | Direct, PASS |
| LK29 | `RegionalLakeShorelineQualificationEvidence` | Missing shoreline wins as first failure for the fixture | Direct, PASS |
| LK30 | Footprint contracts and RG06 | Neighboring regional identity; no partial-edge lake integration | Existing kernel + no lake-edge run, PARTIAL |
| LK31 | `RegionalRequestOrderVerificationTest`; bounded benchmark modes | Fresh-provider forward/reverse/shuffle; three uncached/shared A/B cases | Bounded, PASS |
| LK32 | `RegionalRequestOrderVerificationTest` | Retained snapshots fingerprint unchanged after later requests | Bounded, PASS |

Source and method identifiers are also retained in the complete source/test package. `PASS` here means only the described fixture and assertions.
