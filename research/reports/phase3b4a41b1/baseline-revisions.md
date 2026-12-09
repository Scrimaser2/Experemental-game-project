# Baseline and revision provenance

| Role | Revision | Use |
|---|---|---|
| Historical pre-routing implementation | `b0183f0247eba6f4d79bfb5b78b6c65695070eae` | Architecture context. |
| Pre-routing baseline A | `1cda2f3f971046b155b29a137e386b7f55fd5db5` | Controlled performance comparator. |
| Extracted implementation B | `225387939ac40d6a95321e5d8b4088a786a26f89` | Performance comparator and prior production. |
| Characterization harness | `feef4032479ef2a1088151e2d1c064093618996f` | Previously committed fingerprint/benchmark harness. |
| Prior evidence and current task baseline | `0d05a524289c668225667f3ff78a42cb65933bc2` | Starting source and actual 203-test baseline. |
| Final production source C | `08661c4dc1f9e730826fab9a6a65d7560fe43e43` | Result/publication implementation. |
| Final characterization source | `a6782c22d9a84caac0362c00bd4b283e80c2b007` | Final direct tests. |

A and B remain in detached worktrees under `/Users/redcollar/.codex/worktrees/phase3b4a41b-baseline/rpg` and `/Users/redcollar/.codex/worktrees/phase3b4a41b1-extracted/rpg`. The request-order harness was applied for the comparison, but production revisions remained A and B. The unrelated user report copy remains untouched and excluded. Prior documentation disagreed on 202 vs 203 tests; the actual extracted-baseline run had 203 passing tests. Current final core XML has 221 passing tests.
