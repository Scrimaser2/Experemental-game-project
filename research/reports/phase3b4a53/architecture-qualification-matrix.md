# Architecture qualification matrix - Phase 3B.4a.5.3

Scoped verdict for this subphase only; the parent Phase 3B.4a.5 verdict
(`PARTIALLY_ACCEPTED`) is not overwritten. Historical distributions are kept separate:
5.2 agent-reported 12 PASS / 13 PARTIAL / 0 NOT_ENFORCED; independent audit
11 PASS / 14 PARTIAL / 0 NOT_ENFORCED (ARCH-012 downgraded pending the A0 fixes).

Post-A0 scoped distribution claimed by this subphase: **12 PASS / 13 PARTIAL / 0 NOT_ENFORCED**
(ARCH-012 re-earned only through the clean standalone proof in
`clean-standalone-gate-verification.md`; if that proof is absent the honest count is 11/14).

| Rule | Full status | Scoped evidence in this revision / remaining gap |
|---|---|---|
| ARCH-001 | PASS | Per-module + combined exact/logical graphs over all compiled production outputs (incl. Android release as a required separate scope), duplicate-identity fail-closed, 0 SCCs. |
| ARCH-002 | PASS | Unchanged (core excludes screens/launchers; content scans). |
| ARCH-003 | PASS | Public-signature analysis incl. class signatures and annotation types; fixtures unchanged. |
| ARCH-004 | PASS | Unchanged (resolved production components). |
| ARCH-005 | PASS | Unchanged (streaming independence). |
| ARCH-006 | PARTIAL | Scoped canonical-terrain evidence strengthened only in changed code (`GameplayTerrainSurface` grid sampling extraction + PROFILES regression); no full semantic dependency proof. |
| ARCH-007 | PARTIAL | Unchanged (no collision subsystem claimed). |
| ARCH-008 | PARTIAL | Unchanged. |
| ARCH-009 | PARTIAL | Core scoped PASS strengthened: derived internal inventory (203 types at A0 incl. regionalstage + the two formerly-missed declarations), class-reference consumption, native nested matching. Adapter-module internals and internal functions/properties remain unqualified. |
| ARCH-010 | PARTIAL | Core scoped PASS retained (logical policy declared for Core only). |
| ARCH-011 | PARTIAL | Core-boundary scoped PASS retained; platform-module internals are Phase 3B.4a.5.5. |
| ARCH-012 | PASS (scoped proof) | Standalone clean invocation over all production variants/test scopes with provenance collisions and compiled controls; see clean-standalone-gate-verification.md. Minified/packaged Android artifacts and dynamic code remain explicitly unqualified. |
| ARCH-013 | PARTIAL | Unchanged (Phase 3B.4a.5.5). |
| ARCH-014 | PARTIAL | Scoped spatial-configuration evidence unchanged except changed terrain code; no promotion. |
| ARCH-015 | PARTIAL | Core-kernel scoped PASS strengthened (method-site nanoTime, field-level mutable-global inversion, kernel-scope completeness assert). No data-flow taint proof; rendering/dynamic inputs unqualified. |
| ARCH-016 | PASS | Unchanged. |
| ARCH-017 | PASS | Unchanged (strengthened fixtures retained). |
| ARCH-018 | PASS | Unchanged. |
| ARCH-019 | PASS | Unchanged. |
| ARCH-020 | PARTIAL | Unchanged. |
| ARCH-021 | PARTIAL | Unchanged (Phase 3B.4a.5.5). |
| ARCH-022 | PASS | Unchanged (root layout policy - note `research/reports/phase3b4a53/` follows the documented layout). |
| ARCH-023 | PARTIAL | Unchanged. |
| ARCH-024 | PASS | Headless pin re-verified at final revision (see headless-runtime-verification.md). |
| ARCH-025 | PARTIAL | Core-boundary scoped PASS retained; platform internals Phase 3B.4a.5.5. |

No rule was promoted on the basis of passing focused tests alone (ARCH-006/014 explicitly
not promoted). The full-rule PASS count is a scoped-evidence statement, not a claim of
25/25 repository-wide closure.
