# Static analysis

## Detekt

- `:core:detektMain` reports 126 findings on the exact baseline source and 126 on the candidate. A forced baseline/candidate rerun is recorded in raw XML and console logs in the review package.
- New `RegionalLake*` production stage files have zero findings in candidate Detekt output.
- Generator `generate` findings remain inherited: cyclomatic complexity 303 → 156, cognitive complexity 296 → 151, and Detekt long-method count 963 → 630. The generator still exceeds configured thresholds and still has inherited class-size, long-method, long-parameter-list and complexity findings.
- Full `./gradlew check` remains failed at `:core:detekt`, with 272 aggregate findings. The architecture gate inside that check passed. Repository-wide Detekt acceptance is not claimed.

## Identity comparison

Exact baseline/candidate XML comparison found 123 unchanged rule/message identities. Three baseline generator findings were replaced by the same three rules with lower measured complexity/length values (303→156 cyclomatic, 296→151 cognitive, 963→630 lines); there were no other changed identities and no new finding in any new lake-stage file. The complete XML and logs are included in `metrics/`.

No suppression or threshold change was made.
