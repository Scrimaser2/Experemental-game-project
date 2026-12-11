# LK01–LK32 contract characterization

`PASS` here means the listed direct test or explicitly reused historical evidence passed. Regional geometry's edge case uses actual preparation and shoreline components with synthetic world input; it does not claim complete procedural seam qualification. Lake performance remains outside this matrix and is `NOT_PROVEN`.

| ID | Status | Executed component / evidence | Fixture and asserted evidence | Limit |
|---|---|---|---|---|
| LK01 | PASS | `RegionalLakeGeometryPreparationTest` | Actual lake-free preparation on a 64×64 region; derived 256×256 grid, 62.5 m cells, empty sample array, zero terrain-sampler calls, authoritative surface metadata | Public provider generation is additionally in the full Core suite |
| LK02 | PASS | `RegionalLakeGeometryPreparationTest` | Actual preparation filters zero-area and zero-fraction inventory, retains logical identity, parent owner/fraction, clipped fractional area, and exact area evidence | Bounded synthetic fixture |
| LK03 | PASS | `RegionalLakeGeometryPreparationTest` | Actual surface lookup, 4× dimensions, cell size, exact sample coordinates and sampled values | Bounded synthetic fixture |
| LK04 | PASS | Prior `RegionalLakeOrchestrationTest` | Direct terminal identity mapping by owned parents | Historical direct evidence |
| LK05 | PASS | Prior `RegionalLakeOrchestrationTest` | Distinct logical IDs colliding on one child fail before mutation | Historical direct evidence |
| LK06 | PASS | Prior `RegionalLakeOrchestrationTest` | External import couples routing, terminal, expected-flow and lake attribution state | Historical direct evidence |
| LK07 | PASS | Prior `RegionalLakeOrchestrationTest` | Foreign outlet rejected; local terminal spillway skipped | Historical direct evidence |
| LK08 | PASS | Prior `RegionalLakeOrchestrationTest` | Canonical first/last crossing positions | Historical direct evidence |
| LK09 | PASS | Prior `RegionalLakeOrchestrationTest` | Duplicate transfer claim rejected | Historical direct evidence |
| LK10 | PASS | Prior `RegionalLakeOrchestrationTest` | Crossing volume tolerance and canonical `#crossing:0` identity | Historical direct evidence |
| LK11 | PASS | Prior `RegionalLakeOrchestrationTest` | Route destination/anchor mutation | Historical direct evidence |
| LK12 | PASS | Prior `RegionalLakeOrchestrationTest` | Balanced measured overflow is imported and returned drainage includes it | Historical direct evidence |
| LK13 | PASS | `RegionalLakeSpillwayFeedbackContractTest` | NaN, ±∞, below/exact/within negative threshold; zero and strict positive-import threshold; exact and exceeded 1.0 balance boundary; diagnostics and mutation state | Controlled actual coordinator inputs; thresholds unchanged |
| LK14 | PASS | Prior `RegionalLakeOrchestrationTest` | Balance mismatch leaves import absent and retains precheck terminal observation | Historical direct evidence |
| LK15 | PASS | `RegionalLakeSpillwayFeedbackContractTest` | Balanced local outlet reaches incompatible physical-source ownership; sorted source IDs, visible terminal observation, no failed-lake attribution/import, unrelated state retained; compatible control | Controlled actual coordinator inputs |
| LK16 | PASS | `RegionalLakeSpillwayFeedbackContractTest` | Exact 0/1 additional resolver calls across all nine required cases; one call for one or multiple positive imports, with full forwarded input state and returned-result identity | Counts the coordinator's conditional re-drain only |
| LK17 | PASS | `RegionalLakeSpillwayFeedbackContractTest` | Sorted `a` then `z` order despite reverse insertion; success→failure and failure→success partial mutation; two failures and conflict overwrite; shared-child accumulation and one re-drain | Historical non-transactional mutation preserved |
| LK18 | PASS | Prior `RegionalLakeOrchestrationTest` | Cascade crossing appears in port attribution without terminal double count | Historical direct evidence |
| LK19 | PASS | Prior `RegionalLakeOrchestrationTest` | Lake water balance avoids duplicate import and terminal flow | Historical direct evidence |
| LK20 | PASS | Prior `RegionalLakeOrchestrationTest` | Wet coverage, flooded area, contours, independent terrain flood | Historical direct/integrated evidence |
| LK21 | PASS | `RegionalLakeShorelineQualificationEvidenceTest` | Independent geometry accepts within/equal rasterization bound and rejects beyond; independent terrain flood can fail despite matching selected geometry; geometry diagnostic precedence | Uses the production qualifier, rasterizer and flood measurer |
| LK22 | PASS | Prior direct bathymetry test plus `RegionalLakeBathymetryReconciliationTest` | Negative hydrological correction uses magnitude; 50 m + 50 m exhausts the shared 100 m budget exactly and remains wet-valid | Existing combined budget preserved |
| LK23 | PASS | Prior `RegionalLakeOrchestrationTest` | Over-budget wet geometry reports the existing audit | Historical direct evidence |
| LK24 | PASS | Prior direct bathymetry test plus `RegionalLakeBathymetryReconciliationTest` | Dry reconciliation, shared remaining budget, unresolved wrong-side cells, exact `1e-12` skip and next representable value | Existing no-op threshold preserved |
| LK25 | PASS | Prior bathymetry contract tests | Hydrology and bathymetry share the configured displacement budget | Historical evidence reused |
| LK26 | PASS | Prior shoreline tests | Initial and final independent terrain-threshold measurements remain distinct | Historical direct evidence |
| LK27 | PASS | `RegionalLakeGraphIntegrationTest` | Actual integration builds canonical nodes/edges, IDs, direction, volume, cascade subtraction, threshold, imported-volume precedence and route-entry/child fallback; validator output asserted | Controlled direct integration fixture |
| LK28 | PASS | Prior lake graph contract tests | Invalid cycles, outlet mismatch, bypass and unauthorized spillway | Historical direct evidence |
| LK29 | PASS | `RegionalLakeShorelineQualificationEvidenceTest` | Exact ordered first failure across missing shoreline/measurement, surface, wet terrain, empty geometry, invalid/out-of-bounds segments, area discrepancy, and bathymetry audit | Existing validation order unchanged |
| LK30 | PASS (bounded synthetic orchestration) | `RegionalLakeGeometryPreparationTest` | Adjacent clipped fragments retain one logical ID/surface and conserve clipped area; partial world-edge lake enters real preparation and shoreline construction with clipped bounds and fine-grid dimensions | No full procedural lake-at-world-edge claim |
| LK31 | PASS (bounded corpus) | `RegionalRequestOrderVerificationTest` and RG01–RG07 differential runner | Fresh provider/world per forward, reverse and deterministic-shuffle sequence; RG04 is lake-bearing; RG07 crossings included; uncached/shared-contract modes compared separately | Request-order tests cover named fixtures, not every world region |
| LK32 | PASS (bounded corpus) | `RegionalRequestOrderVerificationTest` | Retained snapshots are re-read after subsequent region generation; lake IDs and full lake-inclusive result fingerprint remain stable | Read-only facade and actual cached-provider fixtures |

## Historical tests not reclassified

LK04–LK12, LK14, LK18–LK20, LK22–LK26 and LK28 remain supported by the exact prior direct tests named in the Phase 3B.4a.4.1c reports. They are reused historical evidence, not newly executed isolated runs; the final complete suite does execute their current source tests and retains current XML.
