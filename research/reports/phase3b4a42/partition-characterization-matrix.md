# Regional partition characterization matrix

| ID | Scenario | Evidence | Status |
|---|---|---|---|
| RP01 | Physical inventory construction | Three-seed inventory fingerprints and regional generation integration | PARTIAL |
| RP02 | Physical inventory validation | Direct duplicate-cell, unsupported-lake and mismatched attribution tests | PASS |
| RP03 | Fractional water term splitting | `RegionalLakeContractTest`: land/lake split and exact accounting checks | PASS |
| RP04 | Deterministic physical term allocation | Direct sorted-weight allocation and residual tests | PASS |
| RP05 | Interior region ownership | Spatial contract and complete region ownership fixtures | PASS |
| RP06 | Exact boundary ownership | Half-open region edges with closed world-edge test | PASS |
| RP07 | Partial world-edge bounds | Seed 24301 partial edge region generation and partition fingerprint | PASS |
| RP08 | Region enumeration validation | Forward/reverse/shuffled canonical hash; invalid enumeration branches are not all isolated | PARTIAL |
| RP09 | Physical contribution reconstruction | Graph path measurements, parent source/destination and partition integration tests | PASS |
| RP10 | Physical transfer volume aggregation | Repeated directed raster contributions collapse to one canonical transfer | PASS |
| RP11 | Canonical horizontal and vertical crossings | Transfer projection and spatial port tests; full directional matrix is not separately frozen | PARTIAL |
| RP12 | Diagonal and corner crossing | Direct diagonal transit versus exact corner crossing fixture | PASS |
| RP13 | Intermediate-region transit | RG07 adjacent-region generation and transit port tests | PASS |
| RP14 | Canonical physical transfer validation | Direct duplicate, endpoint ownership and invalid path fixtures | PASS |
| RP15 | Graph-derived transfer volume verification | Partitioner independently compares emitted transfer contributions with graph paths | PASS |
| RP16 | Multi-region lake accounting | Accounting-only lake redistribution test; no fabricated physical crossing | PASS |
| RP17 | Lake donor and receiver ordering | Deterministic partition identity across enumeration; direct multi-donor ordering is not isolated | PARTIAL |
| RP18 | Regional ledger assembly | Direct regional water accounting and partition ledger tests | PASS |
| RP19 | Partition identity | Canonical hash tested under reverse and deterministic shuffled enumeration | PASS |
| RP20 | Alternate region enumeration | Forward, reverse and seeded shuffled enumeration hashes agree | PASS |
| RP21 | Regional parent topology contract | Regional contract materialization and downstream RG corpus; all malformed topology permutations not isolated | PARTIAL |
| RP22 | Regional source and destination contract | Parent route lake destination tests and RG corpus | PARTIAL |
| RP23 | Regional lake fragment contract | Existing `RegionalLakeContractTest` constructor/fragment invariants | PASS |
| RP24 | Retained partition and contract stability | Differential output is stable; no final test mutates/reuses a retained partition after subsequent contract materialization | NOT_PROVEN |

Partition fingerprint order is significant where the existing API publishes caller order. Canonical identities, canonical hash, transfer volumes and ledgers are compared where their contract is order-independent.
