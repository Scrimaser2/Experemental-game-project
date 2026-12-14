# Global hydrology characterization matrix (Phase 3B.4a.4.2.1)

This matrix is the Phase 3B.4a.4.2.1 delta over the historical Phase 3B.4a.4.2 matrix. All previously `PASS` rows remain based on the same executable evidence. The eight rows below that were `PARTIAL`/`NOT_PROVEN` are now closed by direct fixtures in `GlobalBasinCascadeContractTest`, `EffectiveHydrologyOrderingAndSpatialTest` and `GlobalHydrologyRetainedContractTest`.

| ID | Scenario | Phase 3B.4a.4.2.1 evidence | Status |
|---|---|---|---|
| GH01 | Depression receiver preparation | `ConservativeHydrologyTest`; full global fingerprints | PASS |
| GH02 | Basin membership and spill identity | Frozen global result fingerprints | PASS |
| GH03 | Basin physical term preparation | `GlobalBasinCascadeContractTest.basin terms retain exact land evaporation infiltration and runoff arithmetic` asserts 350 m bottom, 50 m band, 0.765 m³/year runoff, 1.0 m³ precipitation, 0.1 m³ evaporation, 0.018 m³ lake infiltration and 1 m² area; the companion case asserts cells at or above the spill are excluded | PASS |
| GH04 | Terrestrial runoff accumulation | Conservative dry-land/depression cases; independent graph ledger tests | PASS |
| GH05 | Basin receiver relationships | `GlobalBasinCascadeContractTest.basin routing claims members and routes every depression cell to its spill port` asserts basin ownership (`[11,11,-1,-1]`), member-to-spill receivers and the published basin record; the cascade fixture independently asserts `receiverByBasin == {10:20}` | PASS |
| GH06 | Deterministic basin topological order | `GlobalBasinCascadeContractTest.basin cascade order is deterministic and independent of the basin input order` compares forward and reversed basin input: identical durable receiver map and `[10, 20]` order | PASS |
| GH07 | Conservative lake equilibrium orchestration | Conservative lake/effective graph fixtures and three-seed lake records | PASS |
| GH08 | Multi-basin overflow propagation | `GlobalBasinCascadeContractTest.measured overflow propagates through a multi basin chain to the terminal discharge` drives a synthetic 6×6 two-basin chain: A overflows 1000, B receives 1000 as external inflow, overflows 1000 and publishes 1000 terminal discharge; A's node names B as downstream lake, B names none. The fixture defines a 10 m band but no lake precipitation/evaporation terms, so B's only added inflow is A's overflow | PASS |
| GH09 | Endorheic and terminal discharge behavior | Conservative lake and effective terminal balance fixtures | PASS |
| GH10 | Existing unsupported basin behavior | `GlobalBasinCascadeContractTest.unsupported basin geometry fails with the established diagnostics` isolates duplicate ID, overlapping ownership, invalid spill cell, invalid outlet cell, non-adjacent spill/outlet and disconnected depression, asserting every established message | PASS |
| GH11 | Conservative graph topology | `EffectiveHydrologyTest`, `ConservativeHydrologyTest`, three-seed fingerprints | PASS |
| GH12 | Legacy graph topology | `EffectiveHydrologyTest` legacy dry-outlet fixture | PASS |
| GH13 | Conservative flow propagation | Analytical land/lake/D8 reconnection fixtures | PASS |
| GH14 | Legacy flow propagation | Legacy dry-raster outlet fixture | PASS |
| GH15 | Graph topological ordering | `EffectiveHydrologyOrderingAndSpatialTest.topological tie order is the canonical ascending node id and ignores input order` proves the lexicographic ready queue and raw-bit-identical sum for forward/reversed node, edge and source input; `duplicate node identities keep the first declaration and reject cycles and missing destinations` proves first-wins duplicates, the supplied cycle message and `Missing destination node missing` | PASS |
| GH16 | Duplicate/missing graph identity behavior | Historical direct duplicate source, invalid receiver and multi-error validator fixtures | PASS |
| GH17 | Graph cycle behavior | Historical direct cycle and invalid topology validator fixtures | PASS |
| GH18 | Spatial path reconstruction | `EffectiveHydrologyOrderingAndSpatialTest.raster depression lake inlet and overflow routes publish auditable spatial metadata` covers raster, internal depression, lake inlet and lake overflow metadata; `unsupported spatial routes retain their exact refusal status and are never silently repaired` isolates `UNSUPPORTED_NO_PARENT_CELL`, `UNSUPPORTED_INVALID_SPILLWAY_PORT`, `UNSUPPORTED_NO_D8_PATH_TO_LAKE`, `UNSUPPORTED_NON_ADJACENT_PATH_STEP:0:3` and `UNSUPPORTED_RECEIVER_IDENTITY_MISMATCH:0:1` | PASS |
| GH19 | Unsupported spatial path classifications | Historical nonadjacent/endpoint/unsupported-flow tests | PASS |
| GH20 | Independent physical quantity validation | Historical negative/nonfinite/reference fixtures | PASS |
| GH21 | Independent node conservation | Historical analytical ledger fixtures | PASS |
| GH22 | Independent world conservation | Historical world inventory audit fixtures | PASS |
| GH23 | Independent spatial path auditing | Historical adjacency/endpoint/spillway checks | PASS |
| GH24 | Independent world source ownership | Historical world source inventory rejection | PASS |
| GH25 | Global result publication stability | `GlobalHydrologyRetainedContractTest.retained global and partition publication survives later world graph and contract generation` fingerprints retained world 175 / seed 24301 lakes, receivers, conditioned surface, nodes, edges, sources, losses and lake equilibria; generates a different world 175 / seed 285101 with its own graph, inventory, partition and contract; then reasserts the retained fingerprint byte-for-byte and proves world B differs | PASS |

The three-seed `global-hydrology-state-v1`, `effective-hydrology-state-v1`, `global-validation-state-v1`, physical inventory, partition and contract observations remain exact matches against the frozen `51c863a` baseline. The final 18-line output SHA-256 is `3f66bda915e8df6a8b4b0d8ae16c4b3827c1a8163596eaf0af0e02d86ad2bf41`, identical to the Phase 3B.4a.4.2 checkpoint.
