# Acceptance matrix

Phase acceptance criteria (specification section 105), evaluated against executed evidence at the
working-tree revision after commit `2842ecd`.

| # | Criterion | Result | Evidence |
|---|---|---|---|
| 1 | All 25 architecture rules qualified against actual scope | **NOT MET** | 10 PASS, 13 PARTIAL, 2 NOT_ENFORCED (`architecture-qualification-matrix.md`) |
| 2 | Required mechanisms integrated into mandatory verification | **PARTIAL** | ARCH-015 and ARCH-024 tasks wired into `check`; other rules keep existing integration |
| 3 | Meaningful negative fixture coverage | **PARTIAL** | New clock/random fixtures; existing spatial/renderer fixtures; platform and API fixtures missing |
| 4 | Automatic discovery of relevant production classes | **MET** (implemented scopes) | 617 kernel classes and 834 core classes discovered without class allowlists |
| 5 | No unresolved architecture violations | **NOT MET** | `geography` ↔ `regionalstage` package SCC |
| 6 | Zero findings under existing Detekt configuration | **NOT MET** | 263 report-level findings remain (284 distinct) |
| 7 | No new suppressions or baseline entries | **MET** | configuration unchanged |
| 8 | Successful root `check` | **NOT MET** | Detekt tasks fail |
| 9 | Successful complete functional verification | **MET** | 432 tests / 67 suites, 0 failures, 0 errors, 0 skipped, exit 0 (`complete-test-suite-inventory.md`) |
| 10 | Successful Android compilation | **MET** | `:android:compileDebugKotlin` exit 0 in the final suite invocation |
| 11 | Successful existing renderer architecture verification | **MET** | `:lwjgl3:terrainRendererArchitectureCheck` passed with Mesh and cycle fixtures detected |
| 12 | Successful actual graphics-free headless execution | **MET** | Adoptium 21.0.6, graphics-free classpath, fingerprint `7d4dcedb...` |
| 13 | Preserved global numerical characterization | **MET** | 18/18 exact component comparisons passed in `:core:researchTest` |
| 14 | Preserved regional numerical characterization | **MET** | RG01-RG07 both modes and pinned identities reproduced |
| 15 | Preserved historical physical restrictions | **MET** | no production numerical code changed |
| 16 | Completed GH25 retained-state verification | **MET** | complete published-state inventory test passed |
| 17 | Completed RP24 retained-state verification | **MET** | retained contracts test passed |
| 18 | Completed relevant RD22 ownership verification | **MET** | partial-failure retention and shared-boundary isolation passed |
| 19 | Completed Legacy Flow compatibility evidence | **MET** | three-seed differential against the historical oracle |
| 20 | No unexplained numerical divergence | **MET** | no divergence in the global, regional or Legacy Flow comparisons |
| 21 | No demonstrated new regression unresolved | **MET** | none demonstrated |
| 22 | Reproducible evidence tied to exact source revisions | **PARTIAL** | baseline revision exact; phase changes committed as `2842ecd` |

Verdict vocabulary: `PHASE_3B4A5_ARCHITECTURE_AND_STATIC_ANALYSIS_PARTIALLY_ACCEPTED`
(criteria 1, 2, 3, 5, 6, 8 remain open).
