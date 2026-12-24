# AUD-56-03 - parent criterion 6 (zero Detekt findings)

## Observation

`parent-reconciliation.md` still listed criterion 6 as `STILL_PARTIAL` with a
possible historical Research debt: "`:core:detektResearch`, `:core:detekt`,
`:research:detekt` historical debt (if still present in this revision, the 5.6
battery records it)".

## Reproduction

- Seven Detekt XML reports of the 5.6 battery
  (`raw/verification/detekt-final/*.xml`) are all empty
  (`<checkstyle version="4.3"></checkstyle>`, 79 bytes each, zero `<error>`).
  An empty XML only proves zero findings; it does not prove that sources were
  analyzed.
- In 6.1 the same seven tasks were re-executed
  (`:core:detektMain :core:detektResearch :core:detekt :research:detekt
  :rendering:detekt :lwjgl3:detekt :android:detekt`). Each Detekt report's
  metrics section proves a non-empty source scope:

| Report | Kotlin files analyzed | Total findings |
|---|---:|---:|
| core (shared report path for the three core tasks) | 229 | 0 |
| research | 8 | 0 |
| rendering | 13 | 0 |
| lwjgl3 | 21 | 0 |
| android | 1 | 0 |
| **Total** | **272** | **0** |

- Configuration is unchanged: `docs/architecture/detekt.yml` SHA-256
  `2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79`, identical
  to the protected input recorded by 5.5. `ignoreFailures = false` and
  `buildUponDefaultConfig = true` (root `build.gradle`).
- No baseline entries: no `detekt-baseline.xml` exists in any module.
- No suppressions: no `@Suppress`/`detekt:` suppression for Detekt was found in
  the production source.

## Disposition

The three originally named Research tasks now report zero findings, and the
coverage proof shows the analyzer actually processed the sources. The
conditions of criterion 6 are satisfied in this revision, so the 6.1
recommendation is **MET**.

This recommendation is recorded in 6.1 only. The 5.6 matrix is not rewritten
and the parent Phase 3B.4a.5 verdict `PARTIALLY_ACCEPTED` is not promoted - that
requires the owner's decision.

## Remaining risk

- The shared report path means the core metrics come from the last core Detekt
  task; all three core tasks declare the same source list, so the scope is
  unchanged, but a per-task report is not retained.
- Detekt rules are static; zero findings is not a semantic proof (see the 13
  PARTIAL architecture rules, which are a different mechanism).
