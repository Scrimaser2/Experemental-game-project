# Static analysis before / after (Detekt)

No Detekt configuration, version, threshold, baseline, suppression or
analyzed source set was changed (verified: no diff under
`docs/architecture/detekt.yml`, no baseline files exist in the modules).
Before-state: Phase 3B.4a.5.1 finals at `af8a554` (production-identical to
its `b13a292` candidate for Core purposes). After-state: this candidate;
raw XML/SARIF in `raw/final/detekt/`.

| Task | Before | After |
|---|---:|---:|
| `:core:detektMain` | 92 | 92 |
| `:core:detektResearch` | 167 | 167 |
| `:core:detekt` (aggregate) | 238 | 238 |
| `:research:detekt` | 18 | 18 |
| `:rendering:detekt` | 7 | 7 |
| `:lwjgl3:detekt` | 0 | 0 |
| `:android:detekt` | 0 | 0 |

Multiplicity-aware identity comparison (rule + normalized `src/…` file +
message, counted with multiplicity) against the Phase 3B.4a.5.1 final XMLs:

- **0 added, 0 removed** in every scope.
- Exactly one relocation: `GameplayTerrainSurface.kt`
  `CognitiveComplexMethod` (`sampleHeightGrid`, complexity 18) moved from
  line 158 to line 162 because the ARCH-015 `PROFILES` wrapper added four
  lines above it. Same finding, not a new one and not a fix.
- Headless launcher changes live in `headlessTest`, outside Detekt's
  configured source sets (unchanged), so they introduce no findings and
  hide none.

Aggregate overlap (unchanged semantics, recomputed with multiplicity):
Core main (92) and Core research (167) are disjoint; union = 259 instances.
The aggregate report (238) is a strict subset; the 21 instances absent from
the aggregate are exactly 16 × `detekt.LongParameterList` and
5 × `detekt.SpreadOperator`. Report-level sum (aggregate-based):
238 + 18 + 7 + 0 + 0 = **263**. Globally unique instances across separate
scopes: 259 + 18 + 7 = **284**. The aggregate must not be added to
main/research. Zero-finding scopes (`lwjgl3`, `android`) remain green.

## Root check

`./gradlew check --continue` on the final tree: exit 1, failures exclusively
`:core:detekt` (238), `:research:detekt` (18), `:rendering:detekt` (7) —
the inherited findings above. Every architecture, fixture, headless,
functional and benchmark task in the graph executed. Log:
`raw/final/root-check.log`. The inherited debt is preserved (not hidden,
not weakened); removing it is Phase 3B.4a.5.3 scope, and the parent-phase
root-`check` target remains PASS-required there.
