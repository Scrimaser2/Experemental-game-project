# Remaining debt

## Static analysis (blocking full acceptance)

| Scope | Findings at baseline | Findings now | Remaining |
|---|---:|---:|---|
| `:core:detektMain` | 92 | 92 | 92 |
| `:core:detektResearch` | 167 | 167 | 167 |
| `:research:detekt` | 18 | 18 | 18 |
| `:rendering:detekt` | 7 | 7 | 7 |
| `:lwjgl3:detekt` | 4 | 0 | closed by the `StreamingDiagnosticLauncher` responsibility extraction |

No rule was disabled, no threshold changed, no suppression or baseline entry was added.
The remaining findings are concentrated in large numerical kernels and research runners:
`RegionalLakeShoreline`, `HydrologyResolver`, `HierarchyPhase3A`, `AdaptiveRegionalRefinement`,
`Phase2FSpatial`, `ConflictAwareRegionalRouter`, `RegionalTerrainGenerator`, `RegionalRiverMetrics`
and the core research runners. Resolving them requires numerically characterized, per-subsystem
refactoring checkpoints (Phase 3B.4a.5 Checkpoints F/G), which are not completed.

## Architecture

- ARCH-001: measured package cycle `geography` ↔ `geography.regionalstage` (391 class references).
  Requires a real boundary correction (shared contracts published from a lower package) plus a
  permanent cycle analyzer with acyclic, 2-package and 3-package fixtures.
- ARCH-003/006/007/008/010/011/013/014/020/021/023/025: PARTIAL with explicit gaps recorded in
  `architecture-qualification-matrix.md`.
- ARCH-009/012: NOT_ENFORCED (internal package API allowlist; production test-helper reference
  gate).
- No public-API signature analyzer, platform adapter leakage fixtures, or package API allowlist.

## Numerical verification

- Global differential corpus (six fingerprint schemas, 18 comparisons), regional corpus
  (163 observations, both cache modes), RG01-PIN/RG05/RG06/RG07 pinned identities and the
  141-category characterization catalogue were **not re-executed** in this session. The final
  complete functional suite of this phase was not executed, so the historical baseline is
  preserved as historical evidence only.
- Checkpoint B tests (GH25, RP24, RD22 extensions, Legacy Flow differential) were executed and
  passed (see final report).

## Performance

```text
Historical routing performance: BLOCKED_REPEATABILITY
Historical lake performance: NOT_PROVEN
Historical performance deferral: DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6
Current hydrology performance: NOT_PROVEN
```

No performance campaign was run. Phase 3B.4a.6 remains responsible.

## Root verification

`./gradlew check` cannot pass while Detekt reports the inherited findings above. This is the
principal blocker for the phase acceptance vocabulary
`PHASE_3B4A5_ARCHITECTURE_AND_STATIC_ANALYSIS_QUALIFICATION_COMPLETE`.
