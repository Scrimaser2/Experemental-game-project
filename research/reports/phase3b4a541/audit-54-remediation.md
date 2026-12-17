# AUD-54 remediation

| ID | Issue | This continuation |
|---|---|---|
| AUD-54-01 | Phase 2F anchor ownership/lifetime | Fixed (fresh state per seed/detail mode) + OOM stringification defect found and fixed; real multi-seed/both-mode comparison vs `1790b30` equivalent. See `phase2f-anchor-lifetime-regression.md`. |
| AUD-54-02 | Incomplete benchmark harness identity | Fixed: versioned v2 scope across Kotlin and shell launcher, external override verified, historical hashes not relabelled. See `benchmark-harness-identity.md`. |
| AUD-54-04 | 25 TerrainResearch findings | Resolved: `TerrainResearch.kt` and all new helper files report zero findings; Core research is exactly the 20 unchanged Replay findings. |
| AUD-54-05 | Finding ledger | Regenerated as a complete 185-row ledger with multiset reconciliation (`finding-ledger.csv`), dispositions and checkpoint fields filled. |
| AUD-54-06 | Comparator | Implemented `tools/research/compare_artifacts.py`; CMP01–CMP16 executable controls pass; real runner artifacts consumed. |
| AUD-54-07 | Aggregate/scope reporting corrections | Aggregate Core Detekt measured from actual XML; overlap reconciled by identity, not by summing scopes. |
| AUD-54-09 | Report consistency | New reports carry actual measured values; prior unsupported aggregate-zero claim is not repeated. |
| AUD-54-03 / AUD-54-08 | Actual comparison/test evidence | Bounded real comparisons executed for every family with obtainable inputs; blocked inputs recorded explicitly (Phase 2B compatibility). Final phase-wide qualification stays in .5.4.3. |
| AUD-541-02 (new) | `HierarchyPhase3A` lost its `README.md` output during 5.4 extraction | Restored; real runner output equivalent to `1790b30`. |

## Architecture assessment

The 5.3 assessment (12 PASS / 13 PARTIAL / 0 NOT_ENFORCED) is preserved; no rule was promoted
because research has fewer warnings.
