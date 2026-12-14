# Regional partition characterization matrix (Phase 3B.4a.4.2.1)

This matrix records the Phase 3B.4a.4.2.1 closure of the seven historical `PARTIAL`/`NOT_PROVEN` partition rows. Non-target rows retain their Phase 3B.4a.4.2 evidence and `PASS` status.

| ID | Scenario | Phase 3B.4a.4.2.1 evidence | Status |
|---|---|---|---|
| RP01 | Physical inventory construction | `GlobalHydrologyRetainedContractTest.physical inventory reconciles land lake and expected precipitation terms` runs `RegionalPhysicalInventoryValidation.validate` on the generated world; separately asserts inventory cell set equals land mask, `precipitation = expected × dryFraction + lakePrecipitation`, `physicalArea = config.cellAreaM2`, `dryFraction + floodedFraction = 1`, lake/dry loss aggregation and 1.0 m³/year source/loss reconciliation | PASS |
| RP02 | Physical inventory validation | Historical duplicate-cell, unsupported-lake and attribution tests | PASS |
| RP03 | Fractional water term splitting | `RegionalLakeContractTest` split/accounting checks | PASS |
| RP04 | Deterministic physical term allocation | Historical sorted-weight allocation and residual tests | PASS |
| RP05 | Interior region ownership | Historical spatial contract fixtures | PASS |
| RP06 | Exact boundary ownership | Historical half-open boundary fixtures | PASS |
| RP07 | Partial world-edge bounds | Historical seed 24301 partial-edge generation/partition fingerprint | PASS |
| RP08 | Region enumeration validation | `RegionalPartitionContractTest.region enumeration permutations preserve ownership and invalid enumerations are rejected` proves forward, reversed and shuffled enumeration produce identical `byCell`; missing, duplicate and out-of-range enumerations are rejected with `Region enumeration must contain each owned region exactly once` | PASS |
| RP09 | Physical contribution reconstruction | Historical graph path measurement and partition integration | PASS |
| RP10 | Physical transfer volume aggregation | Historical repeated-contribution collapse | PASS |
| RP11 | Canonical horizontal and vertical crossings | `RegionalPartitionContractTest.canonical horizontal and vertical crossings preserve direction and endpoint geometry` freezes both directions on a horizontal boundary and the vertical boundary endpoint; `directional boundary transfers reconstruct both horizontal and vertical crossings` asserts canonical transfer IDs, both source/destination region pairs, volumes 10/20 and crossing coordinates x=2000 / y=2000 | PASS |
| RP12 | Diagonal and corner crossing | Historical diagonal transit versus exact corner fixture | PASS |
| RP13 | Intermediate-region transit | Historical RG07 transit port fixtures | PASS |
| RP14 | Canonical physical transfer validation | Historical duplicate/endpoint/path fixtures | PASS |
| RP15 | Graph-derived transfer volume verification | Historical independent graph/transfer comparison | PASS |
| RP16 | Multi-region lake accounting | Historical accounting-only redistribution | PASS |
| RP17 | Lake donor and receiver ordering | `RegionalPartitionContractTest.lake accounting allocation orders donors and receivers canonically per lake` fixes canonical allocation across four regions and asserts exact transfer IDs (`lake-internal:L:0,0:1,1`, `...:0,0:1,0`, `...:0,0:0,1`), donor/receiver direction and amounts; the unbalanced and disconnected-region failure branches assert their exact messages | PASS |
| RP18 | Regional ledger assembly | Historical direct ledger tests | PASS |
| RP19 | Partition identity | Historical reverse/shuffled canonical hash | PASS |
| RP20 | Alternate region enumeration | Historical forward/reverse/shuffled hash agreement | PASS |
| RP21 | Regional parent topology contract | `RegionalPartitionContractTest.parent topology and source destination contracts expose only authoritative owned state` freezes `parentCellIds`, `parentOwnership`, internal topology `{0→1,1→2,2→3}`, destinations including the `-1` terminal, original/conditioned elevation maps and physical terms; `empty and cross-region parent topology never leaks into the local contract` freezes empty and cross-region boundaries. Malformed mandatory permutations are directly isolated under RD07 | PASS |
| RP22 | Regional source and destination contract | The same contract fixture freezes the two owned physical terms (net 8.0 and 0.0), `localNetRunoffBudgetM3PerYear = 8.0`, lake membership, authoritative lake surface elevation 20.0, the authoritative lake destination `{0:lake-A}` and an independent source-budget discrepancy of 0.0 | PASS |
| RP23 | Regional lake fragment contract | Historical `RegionalLakeContractTest` invariants | PASS |
| RP24 | Retained partition and contract stability | `GlobalHydrologyRetainedContractTest` fingerprints the retained partition canonical hash, per-cell ownership, physical/lake transfers, ledgers and mandatory river IDs, plus the materialized region contract; after generating world B, its graph B, inventory B, partition B and contract B, it reasserts the retained partition/contract fingerprints exactly and confirms rematerializing contract A from retained inputs equals the retained contract | PASS |

Partition fingerprint order remains significant where the existing API publishes caller order. All targeted fixtures assert published records, not re-derived convenience copies.
