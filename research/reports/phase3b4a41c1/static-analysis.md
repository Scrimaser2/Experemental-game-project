# Static analysis

## Detekt

The complete `./gradlew check` executed Core Detekt and failed at `:core:detekt` with 272 findings. `core/build/reports/detekt/main.xml` contains 126 `detektMain` findings, the same count reported for the pre-lake routing source revision `08661c4dc1f9e730826fab9a6a65d7560fe43e43`.

Normalized comparison of the two main reports shows 126/126 rule/declaration/message identities shared after complexity and length values are normalized. The exact raw messages have 123 identical entries and three numeric-only changes on `RegionalTerrainGenerator.generate`: cyclomatic complexity 303→156, cognitive complexity 296→151, and Detekt length 963→630. They are the same three generator findings with improved measurements; they are not new independent violations.

All ten `RegionalLake*.kt` production files in `geography/regionalstage` have zero current main Detekt findings. No thresholds, baselines, suppressions or source-set exclusions were changed. The new characterization code introduced no new production warning identity.

The repository-wide Core total remains 272; full Detekt acceptance is not claimed. Current and historical XML, normalized identity comparisons and counts are in `static-analysis/`.
