# Baseline and revisions

| Revision | Meaning in this subphase |
|---|---|
| `af8a554588db7653153b05f44aa9e00382395e28` | Verified starting HEAD (actual `git rev-parse HEAD` at task start; branch `main`, tracking `origin/main` with no divergence) |
| `b13a29284f946c8d7c65715d395a09235ef4ec2d` | Previous boundary correction, graph gate, residual tests, headless pinning (unchanged ancestor) |
| `a0a2b892d15033da4187578a8faa74cbcbd7f6c6` | Previous architecture evidence baseline |
| `2842ecdc830967b354b24c7ccdbca24e500a6816` | Previous implementation checkpoint |
| `1bcf1398add879d5164b49284aa1b6e21ba517f0` | Original Phase 3B.4a.5 starting baseline |
| `3a353d3c30d59e4b4f032f7037a88db8f93410b2` | Last pre-architecture numerical implementation |
| `51c863afd9d615b351a029a9a544373602c4ffbe` | Historical Legacy Flow reference (evidence retained, not re-run; see `ownership-and-legacy-regression.md`) |

Working-tree state at start: clean except one pre-existing unrelated
untracked file
(`research/reports/phase3b4a3/final-report — копия.md`), preserved untouched
throughout. No reset, discard, or push was performed.

Verified starting state (reproduced at Checkpoint A,
`raw/checkpoint-a/baseline-gates.log`, exit 0 for the combined gate run):

| Metric | Baseline (measured) |
|---|---:|
| Core main compiled classes | 617 |
| Exact Core packages / interpackage edges | 8 / 13 |
| Core exact and logical SCCs | 0 / 0 |
| `geography → regionalstage` class-reference pairs | 0 |
| `regionalstage → geography` class-reference pairs | 415 (Phase 3B.4a.5.1 inventory) |
| Existing graph analyzer unit tests | 15 |
| Functional tests | 432 (287 core / 86 researchTest / 29 rendering / 30 lwjgl3), 67 XML files |
| Global / regional differential observations | 18 / 163, exact hashes as established |
| Benchmark infrastructure tests | 26 PASS |
| Android debug Kotlin compilation | PASS |
| Architecture distribution (audited) | 9 PASS / 14 PARTIAL / 2 NOT_ENFORCED |
| Detekt coreMain / coreResearch / coreAggregate | 92 / 167 / 238 |
| Detekt research / rendering / lwjgl3 / android | 18 / 7 / 0 / 0 |

Final implementation and evidence commit hashes are recorded in
`reproduction.md` and `manifest.json` after packaging.
