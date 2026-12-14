# Baseline revisions and discrepancy reconciliation

| Revision | Meaning | HEAD relationship |
|---|---|---|
| `a0a2b892d15033da4187578a8faa74cbcbd7f6c6` | Latest verified remote evidence and architecture matrix; verified starting HEAD of this subphase | start |
| `2842ecdc830967b354b24c7ccdbca24e500a6816` | Previous implementation checkpoint (Phase 3B.4a.5) | `2842ecd..a0a2b89` has no production-source diff (verified), only evidence/matrix publication |
| `1bcf1398add879d5164b49284aa1b6e21ba517f0` | Phase 3B.4a.5 baseline | ancestor |
| `f3168e7f0bfa0fd0ef3b3a2805c6dc8948028826` | Earlier contract-test checkpoint | ancestor |
| `3a353d3c30d59e4b4f032f7037a88db8f93410b2` | Last pre-architecture numerical implementation | ancestor |
| `51c863afd9d615b351a029a9a544373602c4ffbe` | Historical pre-hydrology-extraction reference for Legacy Flow | ancestor; run in isolated worktree |
| `b13a292` (short) | This subphase's implementation commit | candidate for all differential comparisons |

Starting state verified before any change: branch `main`, HEAD `a0a2b89`, one
unrelated untracked file under `research/reports/phase3b4a3/` (preserved untouched
throughout; never staged).

## Reconciled discrepancies in preceding evidence

1. **Phase 3B.4a.5 `remaining-debt.md` vs final XML.** The older report claims the
   full suite and numerical corpus were not rerun; the final Phase 3B.4a.5 evidence
   in fact contains 432 functional tests (67 suites, 0 failures) and the matching
   18 global / 163 regional observations. The historical report is preserved
   unchanged; this subphase's baseline (above) follows the final XML, and the
   discrepancy is recorded here rather than propagated.
2. **Architecture matrix distribution.** The Phase 3B.4a.5 agent matrix reported
   10 PASS / 13 PARTIAL / 2 NOT_ENFORCED with ARCH-015 = PASS. The independent
   audit adjusted this to 9 PASS / 14 PARTIAL / 2 NOT_ENFORCED (ARCH-015 remains
   PARTIAL because mutable global state / implicit environment inputs are not
   fully enforced). This subphase starts from the adjusted distribution; see
   `architecture-qualification-matrix.md`.
3. **Detekt totals.** 263 (report-level, aggregate-based) and 284 (separate-scope
   sum) are both explained by identity analysis in
   `static-analysis-before-after.md`; neither is quoted as a unique-defect count
   without the deduplication performed there (result: 284 unique identities).
4. **LWJGL Detekt baseline XML.** `phase3b4a5/raw/detekt-baseline/lwjgl3-detekt.xml`
   (4 findings) predates the lwjgl3 extraction inside commit `2842ecd`; the valid
   "before" for this subphase is the Phase 3B.4a.5 final table (lwjgl3 = 0), which
   matches the after-state here.
