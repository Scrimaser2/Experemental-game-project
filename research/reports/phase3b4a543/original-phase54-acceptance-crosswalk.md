# Original Phase 5.4 acceptance crosswalk (A01–A22)

Historical statuses are those of `research/reports/phase3b4a54/acceptance-matrix.md`
and are not replaced. The "5.4.3" column is the current cumulative assessment.

| ID | Historical | 5.4.3 assessment | Reason |
|---|---|---|---|
| A01 | PASS | PASS | baseline 0/167/156/18/7 and 185 IDs retained in the ledger |
| A02 | PARTIAL | PARTIAL | complete entrypoint inventory recorded, but several modes carry bounded, not full, receipts |
| A03 | PARTIAL | PASS | predeclared schemas and comparator sensitivity now fail-closed with reproduced probes |
| A04 | PARTIAL | PARTIAL | AUD-53 lineage truths unchanged; 5.4.3 errata only for two prose figures |
| A05 | PASS | PARTIAL | raw-bit D-infinity cross-revision PASS, but Phase 2B historical authentication is unproved |
| A06 | PARTIAL | PARTIAL | TerrainResearch/Noise receipts carried; noise full 200-seed A–F executed, TerrainResearch still bounded |
| A07 | PARTIAL | PARTIAL | Resolution PNG-on still unresolved; Topology/Phase2F carried |
| A08 | PARTIAL | PARTIAL | Replay clean-revision provenance and focused runs qualify, full corpus pending; authentic Phase 2B archive missing |
| A09 | PASS | PASS | benchmark identity v2 unchanged; no speedup claim |
| A10 | PARTIAL | PARTIAL | atlas/diagnostics carried, no fresh decoded-pixel run |
| A11 | PARTIAL | PARTIAL | entrypoint inventory complete, several required entrypoints carried |
| A12 | PARTIAL | PARTIAL | research detekt 0 for changed files; final seven-scope run pending |
| A13 | PASS | PASS | seven Rendering identities unchanged, no scope transfer |
| A14 | PARTIAL | PARTIAL | production diff empty; all non-Replay entrypoints unchanged; Phase 2B historical authentication missing |
| A15 | NOT_RUN | PARTIAL | architecture gate to be run in final gates |
| A16 | PARTIAL | PARTIAL | final functional suite and Android compiles pending |
| A17 | NOT_RUN | PARTIAL | global/regional characterization pending final gates |
| A18 | NOT_RUN | PASS | Legacy fresh cross-revision executed and matches the pin |
| A19 | PARTIAL | PARTIAL | output isolation and receipts improved; final archive pending |
| A20 | PARTIAL | PARTIAL | root check to be run; only inherited Rendering failure expected |
| A21 | PARTIAL | PARTIAL | checkpoint ledger and raw evidence in progress |
| A22 | BLOCKED | PARTIAL | compact archive pending |

Errata supplements (not rewrites): 5.4.2 final report 4,116 LOC and acceptance A20
652,362 bytes are corrected in `audit-542-remediation.md`.

5.4.1 sub-rows reconciled separately: A08 still needs the authentic 200-seed archive;
A14 is satisfied for every required non-Replay entrypoint only at carried-evidence
level.

5.4.2 audit reconciliation: AUD-542-01/02/03 remediated with controls; AUD-542-04
handled as errata.

Original 5.4 verdict remains PARTIALLY_ACCEPTED until every applicable A row is
proved; a scoped subphase verdict is reported separately.
