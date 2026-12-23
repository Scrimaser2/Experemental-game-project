# Protected diff

Implementation commit `656605eee1a26a0291c446c86502ca2a6b1488c3` against start
`a6c99d69a6514282d20eb84121b55a55864dba1c`.

```
git diff --name-status a6c99d69a6514282d20eb84121b55a55864dba1c 656605eee1a26a0291c446c86502ca2a6b1488c3
```

| Status | Path | Category |
|---|---|---|
| A | `rendering/src/test/kotlin/com/dungeonMaster/generation/TilePainterWitnessTest.kt` | test |
| A | `rendering/src/test/resources/render-witness-plan.json` | test resource |
| A | `tools/rendering/gl-qualification-plan.json` | tooling |
| A | `tools/rendering/gl-qualification-plan.json.sha256` | tooling |
| A | `tools/rendering/tests/data/README.md` | tooling test data |
| A | `tools/rendering/tests/data/candidate-report.json` | tooling test data (5.5 report copy) |
| A | `tools/rendering/tests/data/reference-report.json` | tooling test data (5.5 report copy) |
| A | `tools/rendering/tests/test_verify_gl_qualification.py` | tooling test |
| A | `tools/rendering/verify_gl_qualification.py` | tooling |
| M | `tools/research/tests/test_verify_campaign_scope.py` | tooling test |
| M | `tools/research/verify_campaign_scope.py` | tooling |

## Protected areas verified unchanged

- **Production source** (`*/src/main/**`): none changed.
- **Assets** (`assets/**`): none changed.
- **Architecture policies, rules, thresholds, baselines** (`docs/architecture/**`,
  `tools/architecture/*policy*.json`, `detekt.yml`, `detekt-baseline.xml`): none changed.
- **Numerical kernels and expected values** (`core/src/main`, `core/src/research`,
  `core/src/researchTest`): none changed.
- **Gradle build files**: none changed in this phase (no new task, dependency or test wiring).
- **Game rules, API, visual result**: no production code changed, so none can change.

The only executable behaviour added is in tests and tooling. `git diff --stat` totals
11 files, 2073 insertions and 17 deletions.
