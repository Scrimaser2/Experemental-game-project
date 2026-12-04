# Static analysis

| Scope | Before | After | Status |
|---|---:|---:|---|
| rendering Detekt | 10 | 10 | Failed at 10 existing findings; no increase after helper extraction |
| lwjgl3 Detekt | 13 | 13 | Failed at 13 baseline findings; new tracker has no finding |
| core Detekt | 290 | 290 | Full `check` failed before downstream tasks |
| research Detekt | 18 | Not isolated | User-provided historical baseline; current sub-count not separately captured |

`architectureCheck` emitted successful evidence for ARCH-002/016/017, ARCH-019, and ARCH-022. This does not upgrade the remaining repository-wide rules; see `docs/architecture/rule-matrix.md`.
