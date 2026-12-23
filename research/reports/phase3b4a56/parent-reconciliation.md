# Parent reconciliation - Phase 3B.4a.5

Three results are kept separate:

1. **Task 5.6** - the integrated architecture/root qualification performed here.
2. **The 25 architecture rules** - their actual state (`architecture-qualification-matrix.md`).
3. **The parent decision** - Phase 3B.4a.5, recorded as `PARTIALLY_ACCEPTED` at its acceptance and
   not promoted by a subphase.

The parent requirements below are reconstructed from the parent's own acceptance matrix
(`research/reports/phase3b4a5/acceptance-matrix.md`, criteria from its specification section 105),
its rule matrix and its final report. They are not replaced by the 5.6 acceptance matrix.

## Original parent criteria

| # | Original criterion | Evidence since the parent | Remaining gap | Decision |
|---|---|---|---|---|
| 1 | All 25 architecture rules qualified against actual scope | 5.1-5.3 strengthened analyzers and fixtures; 5.6 consolidated the matrix | 13 rules remain PARTIAL (adapter/platform internals, no semantic/data-flow proofs, no collision subsystem, no GPU owner) | STILL_PARTIAL |
| 2 | Required mechanisms integrated into mandatory verification | `architectureCheck` now runs package graphs, internal API, deterministic kernels, production/test isolation, headless; root `check` depends on it | Several rules have no mechanism at all (ARCH-006/007/008/014/020/021/023) | STILL_PARTIAL |
| 3 | Meaningful negative fixture coverage | Fixtures exist for ARCH-001/002/003/004/005/009/010/011/012/015/016/017/018/019/022/024/025 scopes | No negative fixture for ARCH-006/007/008/013/014/020/021/023 | STILL_PARTIAL |
| 4 | Automatic discovery of relevant production classes | Scopes derive from compiled outputs; no per-class allowlists; 5.6 re-ran the unchanged discovery | Adapter internals not all classified | MET for implemented scopes |
| 5 | No unresolved architecture violations | 5.1 closed the measured Core logical SCC; repository graph 0 SCCs | Internal-API/adapters and platform internals remain unqualified | STILL_PARTIAL |
| 6 | Zero findings under existing Detekt configuration | 5.3 `:core:detektMain` 0; 5.5 `:rendering:detekt` 7 → 0 | `:core:detektResearch`, `:core:detekt`, `:research:detekt` historical debt (if still present in this revision, the 5.6 battery records it) | STILL_PARTIAL |
| 7 | No new suppressions or baseline entries | Unchanged Detekt config and baseline through 5.1-5.5; 5.6 adds none | - | MET |
| 8 | Successful root `check` | 5.5 recorded exit 0 on its revision; 5.6 re-runs it on the 5.6 candidate | Result in `final-report.md` | MET at 5.5, re-verified in 5.6 |
| 9 | Successful complete functional verification | 479 tests / 75 suites at 5.5, 0 failures | - | MET |
| 10 | Successful Android compilation | debug+release compile only, no device | Runtime remains untested | MET (compile), device NOT_RUN |
| 11 | Successful existing renderer architecture verification | `:lwjgl3:terrainRendererArchitectureCheck` passes with fixtures | - | MET |
| 12 | Successful graphics-free headless execution | Separate JVM, pinned fingerprint, six negative controls | Core generation only, not GPU | MET |
| 13 | Preserved global numerical characterization | 18/18 exact, SHA-256 `3f66bda9...` | - | MET (re-pinned in `numerical-pins.md`) |
| 14 | Preserved regional numerical characterization | 163/163, SHA-256 `0305a74f...`, RG01/RG05/RG07 cases reproduced | - | MET (re-pinned in `numerical-pins.md`) |
| 15 | Preserved historical physical restrictions | No numerical kernel changed through 5.5; 5.6 changes no production code | - | MET |
| 16 | Completed GH25 retained-state verification | Passed in parent | - | MET |
| 17 | Completed RP24 retained-state verification | Passed in parent | - | MET |
| 18 | Relevant RD22 ownership verification | Passed in parent | - | MET |
| 19 | Legacy Flow compatibility evidence | Three-seed differential against the historical oracle in parent | - | MET |
| 20 | No unexplained numerical divergence | None in global, regional or Legacy comparisons | - | MET |
| 21 | No demonstrated new regression unresolved | None demonstrated through 5.5 | - | MET |
| 22 | Reproducible evidence tied to exact source revisions | Every subphase records start/implementation/evidence revisions and archives | Evidence of this phase is a separate commit from implementation by design | MET |

## The 25 rules at parent acceptance

The parent matrix was **10 PASS / 13 PARTIAL / 2 NOT_ENFORCED** (independent audit: **9 PASS / 14
PARTIAL / 2 NOT_ENFORCED**, ARCH-015 downgraded). The later preserved full-rule distribution is
**12 PASS / 13 PARTIAL / 0 NOT_ENFORCED**, with ARCH-015 still PARTIAL (Core-kernel scoped PASS) and
ARCH-009 now PARTIAL instead of NOT_ENFORCED.

## Parent decision

- **Verdict preserved**: `PARTIALLY_ACCEPTED`.
- Reasons: criteria 1, 2, 3, 5 and 6 remain incomplete; the 25-rule set is not fully qualified;
  device/GPU-viewer/performance surfaces stay outside proven scope.
- A later subphase's scoped verdict - including this 5.6 result - does not overwrite the parent.
  Promotion requires the owner's decision, not an agent's arithmetic.
