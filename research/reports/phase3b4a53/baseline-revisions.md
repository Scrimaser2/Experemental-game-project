# Baseline revisions - Phase 3B.4a.5.3

| Revision | Meaning |
|---|---|
| `b16fdeb72e9c53bf800bb3f123fd1069336c1613` | Starting HEAD (Phase 3B.4a.5.2 evidence HEAD). Verified as actual `git rev-parse HEAD` at task start; no advancement had occurred. |
| `e83deedda47fee0e8ba782fb82f6e63fd2abe54a` | Phase 3B.4a.5.2 implementation. |
| `af8a554588db7653153b05f44aa9e00382395e28` | Phase 3B.4a.5.1 evidence HEAD. |
| `b13a29284f946c8d7c65715d395a09235ef4ec2d` | Regional boundary correction (historical Legacy comparison candidate). |
| `a0a2b892d15033da4187578a8faa74cbcbd7f6c6` | Previous architecture baseline. |
| `2842ecdc830967b354b24c7ccdbca24e500a6816` | Initial architecture implementation. |
| `1bcf1398add879d5164b49284aa1b6e21ba517f0` | Original Phase 3B.4a.5 baseline. |
| `3a353d3c30d59e4b4f032f7037a88db8f93410b2` | Last pre-architecture numerical implementation. |
| `51c863afd9d615b351a029a9a544373602c4ffbe` | Historical Legacy Flow reference revision. |

Working-tree safety at start: clean except the preserved unrelated untracked file
`research/reports/phase3b4a3/final-report — копия.md` (Oct 2026 copy), which was never staged,
modified, or removed. No reset/clean/force/history rewrite was used. Historical evidence
directories (`phase3b4a51`, `phase3b4a52`, ...) are unchanged.

Implementation commits in this subphase:

| Commit | Content |
|---|---|
| `cb0d59d` | A0: AUD-52 enforcement hardening before numerical edits. |
| `881e5d6` | Checkpoint B: global generation (23 findings). |
| `728d255` | Checkpoint C: graph/partition/independent balance (8). |
| `783ebf4` | Checkpoint D: routing/refinement/drainage contracts (17). |
| `1982aa0` | Checkpoint E: regional lake footprint/graph/shoreline (20). |
| `c50cae5` | Checkpoint F: hierarchy/spatial/terrain (19). |
| `3e65efc` | Checkpoint G: generator orchestration + snapshot (5). |
| `d1dab3b` | nanoTime method-site policy update for the decomposed generator stages. |

Toolchain measured locally: Gradle wrapper 9.5.1; Gradle toolchain JDK Eclipse Adoptium
21.0.6+7 (the host default `java` is OpenJDK 24, but Gradle toolchains resolve JDK 21 for
compilation - verified from the running Gradle daemon command line); Python 3 for the
architecture tools. Detekt 2.0.0-alpha.3 with the unchanged `docs/architecture/detekt.yml`.

Baseline reproduction (before any edit):

- `:core:detektMain` reported exactly 92 issues; normalized comparison against the retained
  5.2 XML showed identity (same files/rules/messages; line numbers identical).
- `:core:test` 287 tests, `:core:researchTest` 86 tests, 0 failures/errors/skips.
- Global differential extraction: 18 observations, SHA-256
  `3f66bda915e8df6a8b4b0d8ae16c4b3827c1a8163596eaf0af0e02d86ad2bf41` (expected).
- Regional differential extraction: 163 observations, SHA-256
  `0305a74f99a806a19fcad621a798c85533a89cc7344e00d402cef3059c0c88af` (expected).
- Legacy historical reference decompressed to 32,003,590 bytes, SHA-256
  `aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121` (expected);
  retained harness SHA-256 `c2f68f514f0109d80fe381e4e23f6b1c5bb7d87a67be10e96188d351c5a80451`.

Push status: nothing was pushed in this task (no explicit push authorization was given).
