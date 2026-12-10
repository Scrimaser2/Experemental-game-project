# Verification

## Passed

- `./gradlew architectureCheck` — passed; spatial and framework dependency checks, negative dependency fixtures, module direction, and root layout passed.
- `python3 -m unittest discover -s benchmarks/tests -v` — 26 tests passed, including full-export validation and the repeatability-versus-host verdict classification.
- Python bytecode compilation for benchmark scripts — passed.
- `bash -n` for benchmark shell scripts — passed.
- JSON parsing for execution protocol and schemas — passed.
- Corrected immutable release validation confirmed A/B/C identities, payload checksums, pinned JDK identity, and archive contents.
- VPS result archive checksum and all extracted payload checksums — passed.
- Corrected campaign data validation — six valid FULL runs, 60/60 rows each, zero truncation, zero invalid attempts; field fingerprints passed.

## Failed checks and gates

- `./gradlew check` failed at `:core:detekt` with 272 findings across production and research sources. No thresholds or suppressions were changed. Gradle also emitted an Android SDK XML version warning.
- VPS repeatability failed the fixed 5% gate in rounds 1 and 2. A/B/C comparison was blocked and was not run.

Architecture verification and benchmark infrastructure checks pass; the performance claim remains unqualified because the repeatability gate did not pass.
