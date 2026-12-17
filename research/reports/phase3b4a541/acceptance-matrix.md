# Acceptance matrix - Phase 3B.4a.5.4.1 (A01-A20)

The original 5.4 A01-A22 matrix stays carried as PARTIALLY_ACCEPTED
(see `parent-acceptance-status.md`); this matrix does not replace it.

| ID | Required evidence | Status | Evidence |
|---|---|---|---|
| A01 | Start revisions, protected hashes, current 45 baseline, original 185 lineage, real aggregate baseline | PASS | `baseline-revisions.md`, `scope-and-protected-source-inventory.md`, `finding-ledger.csv`, `raw/detekt/` (baseline aggregate 156 → final 19) |
| A02 | Independent `1790b30` worktree, actual reference outputs, authentic inputs, predeclared policies | PASS | worktree `rpg-541-ref`, `tools/research/policies/*.json`, `raw/logs/` |
| A03 | Comparator executable, CMP01-CMP16, real artifact smoke comparison, fail-closed | PASS | `comparator-negative-controls.md`, 21 tests OK, `research-artifact-comparison.md` |
| A04 | AUD-54-01 reproduced defect and bad-vs-baseline evidence, minimal corrected ownership | PASS | `phase2f-anchor-lifetime-regression.md`; shared anchors at `551c6b7` vs fresh per seed/mode; retained-bad-implementation control in `raw/logs/` |
| A05 | Phase2F corrected equivalence, both pairs, report/diagnostics, immutable inputs | PASS | `cmp-phase2f.json`, `cmp-phase2f-reportcopy.json`, SHA-256 before/after identical |
| A06 | Complete benchmark identity, fallback/external consumers, helper-only mutations, historical compatibility | PASS | `benchmark-harness-identity.md`; wrong-digest rejected, correct digest accepted |
| A07 | Real bounded runtime benchmark protocol comparison, no timing-performance claim | PASS | `cmp-bench.json`; fingerprints identical; 2 cases × 2 modes × 1 sample |
| A08 | Compatibility path defect verified and corrected; D-infinity independent parity verified | BLOCKED | Provenance path corrected and tested (`compatibility-provenance-verification.md`); the runner itself is `BLOCKED_INPUT` (no 200-seed Phase 2B archive, no bounded mode). The independent `DInfinityFlowRouterTest` suite passes and FLOW_ONLY D8+DINF outputs are equivalent, but a dedicated pre/post raw-bit reference-vs-optimized campaign was not executed here. |
| A09 | TerrainResearch options/seeds/config/manifest/report-mode/invalid-input preserved and tested | PASS | `terrain-research-contract-characterization.md`, `TerrainResearchDecompositionTest` |
| A10 | Measurement/row ownership integrated, no duplicate inactive algorithm, exact artifacts | PASS | `terrain-research-responsibility-map.md`; all CSVs equivalent |
| A11 | River geometry, Strahler, direction, sinuosity, intersections, paired/bootstrap semantics | PASS | existing `TerrainResearchTest` entrypoints retained + artifact equivalence |
| A12 | Report/summary/writer/SpreadOperator and PNG on/off diagnostics exact; saved-artifact reconstruction; input integrity | PASS | `cmp-terrain.json` (PNG decoded), `cmp-terrain-nopng.json`; report-from identical output |
| A13 | 25 TerrainResearch findings resolved; Core research 20 only in unchanged Replay; zero new; 165/185 | PASS | `static-analysis-before-after.md`, `finding-ledger.csv` |
| A14 | Non-Replay family execution matrix, bounded comparisons, authentic blocked inputs, no false promotion | PARTIAL | `research-execution-matrix.csv`: all families with obtainable inputs equivalently compared; `terrainPhase2BCompatibility` = BLOCKED_INPUT |
| A15 | Protected diff empty; seven Detekt scopes measured; aggregate overlap reconciled; rendering 7 unchanged; unique 27 | PASS | `scope-and-protected-source-inventory.md`, `static-analysis-before-after.md` |
| A16 | Architecture gates and analyzer controls pass; graph inventories; standalone isolation; headless pin and controls | PASS | `architecture-qualification-matrix.md`, `headless-runtime-verification.md` |
| A17 | Original 433 tests retained, new regression tests, no failures; Android debug/release; analyzer/benchmark/comparator counted separately | PASS | `complete-test-suite-inventory.md` (449 functional), `raw/junit/` |
| A18 | Global 18/18 and regional 163/163 exact; current Legacy tests and verified historical hashes | PASS | `global-differential-characterization.md`, `regional-differential-characterization.md`, `legacy-flow-regression.md` |
| A19 | Root check exact exit and failed tasks only inherited deferred findings; report corrections; limitations retained; no promotion | PASS | `raw/logs/final-check.log`, `audit-54-remediation.md`, `parent-acceptance-status.md` |
| A20 | Ledger, raw receipts, comparator reports, manifest/ZIP closure, reproducibility instructions, exact SHAs | PASS | `finding-ledger.csv`, `reproduction.md`, `manifest.json` |

Scoped verdict: **PARTIALLY_ACCEPTED** - A08 and A14 have authentic blocked inputs. All other
criteria have executed evidence.
