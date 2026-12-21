# Campaign scope plans

Immutable expected plans consumed by `tools/research/verify_campaign_scope.py`.
Each plan is self-hashed (`plan_sha256` over canonical JSON without that field);
expected case keys are source-derived and file inventories come from the reference
side, never from the candidate.

| Plan | Mode | Cases | Units | Reference/candidate files | Plan SHA-256 |
|---|---|---:|---:|---|---|
| `replay-full.plan.json` | full | 14 | 14 | 217 / 218 | `8ffd07608091e548178c7954c7cef2eb9b3f797e77c0fec5cdd7951864df0ad8` |
| `replay-gzip.plan.json` | gzip | 1 | 1 | 61 / 62 | `a2af06719b4be10e251378e040d461e61d89b4f3120d918f803787e74bc8240d` |
| `hierarchy-lake-region-on.plan.json` | lake-region-on | 5 | 5 | 162 / 162 | `fe79438f54d99cce77e3ab66b8909397b7cbb8b4f6dbc7f1831a01bb30f4aaa9` |
| `regional-partition-qualification.plan.json` | qualification | 40 | 40 | 12 / 12 | `7766f746194d0b49a93a525e4e905013d3030f2e5b704f15725c986cd9b379af` |
| `terrain-research-default-png-on.plan.json` | default-png-on | 200 | 200 | 50 / 50 | `64984b9100cca480062d9508d13f89c775719587ec4da0e44df2948a4b4f6e21` |

`*-expected-keys.json` are the source-derived ordered case lists embedded in the
plans (Replay keys are `seed:raster:from:to`; campaign keys are the seed or
`seed:region_size`).

Replay plans are `CARRIED_VERIFIED` (retained 5.4.3 trees, fresh scope admission).
The C1-C3 plans were fixed before the qualified candidate runs recorded in
`campaign-receipts/`. C4 has no plan: its full artifact inventory requires a full
reference execution, which is blocked by the missing 200-seed baseline-v6 input
(`../campaign-execution-and-resources.md`).
