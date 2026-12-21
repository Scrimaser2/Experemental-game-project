# Checkpoint ledger

| Checkpoint | Status | Evidence |
|---|---|---|
| C00 Bootstrap | DONE | baseline-revisions.md; task worktrees at c948725 / 1790b30 / 51c863a; owner HEAD 7c327f9 untouched |
| C01 Reproduce audit | DONE | 8/8 original exits reproduced; original comparator blob `fdc6044…`, policy blob `f12acef…` (raw/comparisons/receipts-original.json) |
| C02 Repair | DONE | implementation commits 33f4f222, c1dba860 |
| C03 Verify admission | DONE | CMP17–CMP26 plus 8 probes; positive distinct-provenance control accepted |
| C04 Replay | DONE | full 14-case clean pair EQUIVALENT (217 vs 218 incl. v2 sidecar); gzip pair EQUIVALENT; historical pair revalidated |
| C05 Phase 2B | DONE WITH RESIDUAL | 200-seed A–F regeneration; compatibility 350017 checks / 0 fails both sides; authentic archive absent |
| C06 D-infinity / Legacy | DONE | dinfinity-independent-raw-bit-qualification.md (1790b30 == candidate); legacy-flow-cross-revision.md (fresh two sides == retained pin) |
| C07 Research mode campaigns | DONE WITH RESIDUALS | research-execution-matrix.csv; most entrypoints carried unchanged, Replay/2B fresh |
| C08 Final gates | DONE | functional 461/71 PASS, Android compiles PASS, architectureCheck PASS, tool tests 59/26/31 PASS; detekt/root only inherited rendering 7 |
| C09 Acceptance | DONE | acceptance-matrix.md (11 PASS / 9 PARTIAL / 0 BLOCKED / 0 FAIL); original A01–A22 crosswalk |
| C10 Packaging | DONE | manifest.json, verified ZIP and external delivery receipt |

Environment note: a first task workspace under the system temporary directory was deleted
externally mid-phase; all work was resumed in `~/.codex/worktrees/phase3b4a543` from the
committed implementation. The only lost evidence was regenerated or re-executed, and no
unregenerated claim is retained.
