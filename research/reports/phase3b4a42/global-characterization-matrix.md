# Global hydrology characterization matrix

Final execution provenance is in [complete-test-suite-inventory.md](complete-test-suite-inventory.md); compact current fingerprints and their XML are under `characterization/`. `PASS` means a direct fixture or frozen differential asserted that contract. `PARTIAL` means executable evidence exists but does not individually close every listed edge case. `NOT_PROVEN` is used where the requested contract was not observed.

| ID | Scenario | Evidence | Status |
|---|---|---|---|
| GH01 | Depression receiver preparation | `ConservativeHydrologyTest`: single and 14×14 depression; full global fingerprints | PASS |
| GH02 | Basin membership and spill identity | Frozen global result fingerprints include lake ownership, routing receivers and cascade nodes | PASS |
| GH03 | Basin physical term preparation | Three-seed hydrology/inventory fingerprints; physical term splitter tests | PARTIAL |
| GH04 | Terrestrial runoff accumulation | Conservative dry-land and depression cases; independent graph ledger tests | PASS |
| GH05 | Basin receiver relationships | Three-seed conservative result fingerprints | PARTIAL |
| GH06 | Deterministic basin topological order | Repeated stable global fingerprints; no separate basin-order fixture | PARTIAL |
| GH07 | Conservative lake equilibrium orchestration | Conservative hydrology/effective graph lake fixtures and three-seed lake records | PASS |
| GH08 | Multi-basin overflow propagation | Generated lake-bearing corpus; no synthetic multi-basin chain dedicated to this extraction | PARTIAL |
| GH09 | Endorheic and terminal discharge behavior | Conservative lake and effective terminal balance fixtures | PASS |
| GH10 | Existing unsupported basin behavior | Preserved generated qualification and lake restrictions; isolated unsupported basin variants not enumerated | PARTIAL |
| GH11 | Conservative graph topology | `EffectiveHydrologyTest`, `ConservativeHydrologyTest`, three-seed graph fingerprints | PASS |
| GH12 | Legacy graph topology | `EffectiveHydrologyTest`: legacy adapter sends dry raster outlets once | PASS |
| GH13 | Conservative flow propagation | Analytical land source, direct lake overflow and ordinary D8 reconnection fixtures | PASS |
| GH14 | Legacy flow propagation | Legacy dry-raster outlet fixture | PASS |
| GH15 | Graph topological ordering | Builder/validator integration and stable graph fingerprints; tie-order-specific fixture is incomplete | PARTIAL |
| GH16 | Duplicate/missing graph identity behavior | Direct duplicate source, invalid receiver and multi-error validator fixtures | PASS |
| GH17 | Graph cycle behavior | Direct cycle and invalid topology validator fixtures | PASS |
| GH18 | Spatial path reconstruction | Generated graph fingerprints plus direct spatial audit cases | PARTIAL |
| GH19 | Unsupported spatial path classifications | Direct nonadjacent jump, missing endpoint and unsupported-flow path tests | PASS |
| GH20 | Independent physical quantity validation | Direct negative/nonfinite volume and invalid reference fixtures | PASS |
| GH21 | Independent node conservation | Analytical ledger, missing source and duplicated transfer fixtures | PASS |
| GH22 | Independent world conservation | World inventory ownership fixture and three-seed independent audits | PASS |
| GH23 | Independent spatial path auditing | Direct adjacency, endpoint and spillway transition checks | PASS |
| GH24 | Independent world source ownership | World-based source inventory rejects omitted ownership | PASS |
| GH25 | Global result publication stability | No final test retained an earlier global result through subsequent world/graph generation | NOT_PROVEN |

The three-seed `global-hydrology-state-v1`, `effective-hydrology-state-v1`, `global-validation-state-v1`, physical inventory, partition and contract fingerprints are exact current-schema comparisons against the frozen `51c863a` baseline. That differential confirms downstream observations; it does not upgrade the `PARTIAL` rows into direct kernel tests.
