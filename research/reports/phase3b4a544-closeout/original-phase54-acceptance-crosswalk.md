# Original Phase 5.4 acceptance crosswalk (A01-A22), closeout recomputation

Date: 2026-12-21. Historical statuses are not replaced; this is a new cumulative
supplement. Column meanings: **hist** = 5.4 acceptance matrix; **5.4.3** and
**5.4.4** = prior assessments; **closeout** = current assessment with this
supplement's receipts. The summary is generated from these rows, not from prose.

| ID | hist | 5.4.3 | 5.4.4 | Closeout | Current reason / receipt |
|---|---|---|---|---|---|
| A01 | PASS | PASS | PASS | PASS | 185-ID ledger referenced by exact path/hash; baseline pins unchanged |
| A02 | PARTIAL | PARTIAL | PARTIAL | PARTIAL | C1-C3 fully executed; C4 full blocked on missing baseline-v6 input (`campaign-execution-and-resources.md`) |
| A03 | PARTIAL | PASS | PASS | PASS | comparator fail-closed; P01-P09 reproduced on the repaired source |
| A04 | PARTIAL | PARTIAL | PARTIAL | PARTIAL | lineage truths unchanged; errata only; no new historical raw |
| A05 | PASS | PARTIAL | PARTIAL | PARTIAL | D-infinity exact carried; Phase 2B historical authentication still unproved (H01) |
| A06 | PARTIAL | PARTIAL | PARTIAL | PARTIAL | TerrainResearch default 200-seed PNG-on now FRESH EQUIVALENT; Flow full still blocked |
| A07 | PARTIAL | PARTIAL | PASS | PASS | bounded two-side PNG-on carried; Topology/Phase2F carried |
| A08 | PARTIAL | PARTIAL | PARTIAL | PARTIAL | Replay full/gzip now FULL_CAMPAIGN_QUALIFIED; authentic Phase 2B archive still missing |
| A09 | PASS | PASS | PASS | PASS | benchmark harness identity protocol unchanged; no speedup claim |
| A10 | PARTIAL | PARTIAL | PARTIAL | PARTIAL | atlas/diagnostics carried; no fresh decoded-pixel run |
| A11 | PARTIAL | PARTIAL | PARTIAL | PARTIAL | inventory complete; C4 still not executed |
| A12 | PARTIAL | PASS | PASS | PASS | research Detekt scopes 0 |
| A13 | PASS | PASS | PASS | PASS | seven Rendering findings unchanged, no scope transfer |
| A14 | PARTIAL | PARTIAL | PARTIAL | PARTIAL | production diff empty; historical authentication missing |
| A15 | NOT_RUN | PARTIAL | PASS | PASS | architectureCheck exit 0 (see `architecture-and-pins.md`) |
| A16 | PARTIAL | PARTIAL | PASS | PASS | 470 functional tests, Android debug+release compile |
| A17 | NOT_RUN | PARTIAL | PASS | PASS | global/regional/headless pins recomputed |
| A18 | NOT_RUN | PASS | PASS | PASS | Legacy now FRESH: triple byte-identical with the historical payload |
| A19 | PARTIAL | PARTIAL | PARTIAL | PARTIAL | output isolation preserved in source; no new streaming run |
| A20 | PARTIAL | PARTIAL | PASS | PASS | root check exit 1 solely at `:rendering:detekt`, reconciled |
| A21 | PARTIAL | PARTIAL | PARTIAL | PARTIAL | checkpoint ledger and receipts delivered; C4 still unexecuted |
| A22 | BLOCKED | PARTIAL | PASS | PASS | verified supplement ZIP with manifest records inside |

Row-derived totals: historical 4 PASS / 14 PARTIAL / 3 NOT_RUN / 1 BLOCKED;
5.4.3 assessment 5 PASS / 17 PARTIAL; 5.4.4 assessment 12 PASS / 10 PARTIAL;
**closeout 12 PASS / 10 PARTIAL**. The PARTIAL IDs are exactly A02, A04, A05,
A06, A08, A10, A11, A14, A19, A21. No parent row was promoted by the closeout.

Original parent verdict remains **PARTIALLY_ACCEPTED**. A05/A06/A08/A14/A21 and
H01 keep the parent open; A02/A11/A19 need their own remaining evidence.

Sub-matrices remain separate and unchanged: 5.4.1, 5.4.2, 5.4.3 (row-derived
13 PASS / 7 PARTIAL; the old prose 11/9 is an errata, not a rewrite) and 5.3
(12 PASS / 13 PARTIAL / 0 NOT_ENFORCED).
