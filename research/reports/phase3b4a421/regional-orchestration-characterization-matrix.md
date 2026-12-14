# Regional orchestration characterization matrix (Phase 3B.4a.4.2.1)

This matrix records the Phase 3B.4a.4.2.1 closure of the historical `PARTIAL` rows. Non-target rows retain their Phase 3B.4a.4.2 evidence and `PASS` status. The fixtures call the existing preparation/evidence/diagnostic/message owners; the coordinator is not bypassed in its published contract.

| ID | Scenario | Phase 3B.4a.4.2.1 evidence | Status |
|---|---|---|---|
| RO01 | Parent-to-child mapping | `RegionalOrchestrationEvidenceContractTest.parent child ownership maps anchors sources transfers and lake cells deterministically` freezes a 4×4/3×3 mapping: `parentToChild`, region parent cells, outgoing/incoming transfer zone anchors, lake child anchor, anchor-to-parent cell and complete anchor cell coverage | PASS |
| RO02 | Zone anchor ownership | The same fixture asserts every child has an owned anchor, every anchor maps to a parent cell and the union of child cells under anchors is exactly the 16 raster cells | PASS |
| RO03 | Generic terminal preparation | Historical regional drainage terminal/destination fixtures | PASS |
| RO04 | Expected destination resolution | Historical authoritative destination reconciliation and regional generator cases | PASS |
| RO05 | Lake destination override ordering | Historical lake routing destination and spillway feedback tests plus RG differential | PASS |
| RO06 | Fixed mandatory topology preparation | Historical mandatory parent path and repaired route tests | PASS |
| RO07 | Shared-boundary conditioning | `shared boundary conditioning propagates the cap and preserves typed connector exclusions` freezes the conditioned profile `4.99/4.98/4.97`, `maximumConditioningM = 5.03`, the over-cap rejection `Shared-boundary conditioning exceeds 50.0 m`, typed-connector exclusion and invalid crossing-child entry exclusion | PASS |
| RO08 | Typed connector exclusion | The RO07 typed-connector branch plus historical typed transit/repair tests | PASS |
| RO09 | Combined displacement budget | Historical shared hydrology/lake configuration and terrain conditioning tests | PASS |
| RO10 | Generic terminal flow evidence | `generic terminal and port discrepancy reports preserve exact measurements and details` freezes a terminal expected 4.0/actual 6.0 discrepancy 2.0, its exact detail string and the measurement flag | PASS |
| RO11 | Generic port discrepancy | The same fixture freezes expected/actual inflow+outflow maps and discrepancy 2.0 with its detail string; the failing drainage branch keeps only the known actual incoming port | PASS |
| RO12 | Independent physical source budget | `independent source budget measures only cell owned terrestrial terms` freezes 0.0 for reconciled land terms and 8.0 when the owned 10.0 land source and 2.0 land loss are absent from the graph, proving lake sources/losses are excluded | PASS |
| RO13 | First destination mismatch | `destination mismatch reads the first child and prints the full ordered trace` freezes the complete single-line trace for child 0 including expected/actual terminal, local runoff, import, anchors, sorted physical sources, source routes, actual path, child parents, ports, incoming/outgoing transfers, parent-source differences and first incompatible edge; a passing drainage result returns `null` | PASS |
| RO14 | Detailed mismatch diagnostic | The RO13 frozen trace plus historical failure corpus | PASS |
| RO15 | Adaptive connector qualification | Historical typed connector route and elevation qualification cases | PASS |
| RO16 | Ordered final qualification message | `final qualification message preserves the established issue order exactly` freezes one message carrying every issue category: conflict, drainage, destination, ordered lake issues, fractional footprint, shoreline, duplicate crossings/cell, connector elevation, boundary discrepancy/details, port discrepancy/details, regional residual tuple with lake net/lake accounting/lake terminal/internal spillway, and physical source-budget discrepancy; a `PASS` status returns `null` | PASS |
| RO17 | Canonical final port publication | RG07 canonical crossing IDs survive both generated regions and modes | PASS |
| RO18 | Effective graph identity preservation | Existing graph identity ordering test and pinned identities | PASS |
| RO19 | Request-order and cache-mode equivalence | Full RG01–RG07 corpus in uncached/shared-contract modes; established request-order tests rerun | PASS |
| RO20 | Retained published regional result stability | `RegionalRequestOrderVerificationTest` retains each snapshot across later requests and compares complete regional fingerprints and identity | PASS |

The existing RT01–RT18 routing and LK01–LK32 lake evidence is preserved. Its tests are included in the final ordinary/research suites; this matrix does not replace those earlier phase reports.
