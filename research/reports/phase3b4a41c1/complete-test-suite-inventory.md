# Complete final test suite

Command, on characterization source revision `262cdf357c1c34966160bcdad2c678a78be7b935`:

```sh
./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test \
          --rerun-tasks --continue --no-daemon --console plain
```

No `--tests`, include, or exclude filter was supplied. The selected Gradle source sets are the normal `test` sets plus the explicitly registered `core:researchTest` source set. Task configuration contains no `Test.include`/`Test.exclude` rule for these suites. The command exited 0.

| Task | XML files | Tests | Failures | Errors | Skips |
|---|---:|---:|---:|---:|---:|
| `:core:test` | 39 | 247 | 0 | 0 | 0 |
| `:core:researchTest` | 6 | 85 | 0 | 0 | 0 |
| `:rendering:test` | 6 | 29 | 0 | 0 | 0 |
| `:lwjgl3:test` | 8 | 30 | 0 | 0 | 0 |
| **Total** | **59** | **391** | **0** | **0** | **0** |

The ordinary Core total includes the established 221-test suite, nine lake orchestration tests from the preceding phase and 17 new closure tests. The research suite adds one RG01–RG07 differential test to its prior 84. The five new direct lake test classes account for 17 of the ordinary Core cases; the full suite's class inventory is preserved in XML.

The previous compact archive's ordinary Core output contains nine tests. That is incomplete relative to its reported 221-test Core suite. Available artifacts do not explain whether the older complete XML was replaced by a filtered run or omitted during packaging, so no claim is made that the older suite failed or was never run. This final execution is complete by its unfiltered task configuration and retained XML.

Evidence files:

- `test-results/final/complete-test-suite-inventory.csv` and `.json` map task, source revision, command, filter, outcome, XML path and test totals.
- `test-results/final/xml-checksums.csv` records the SHA-256 for each complete XML file.
- `test-results/final/core-test/`, `core-researchTest/`, `rendering-test/`, and `lwjgl3-test/` contain the full raw task results.
- `test-results/final/focused-test-inventory.csv` identifies the 17 new direct ordinary Core cases.
- `test-results/final/request-order-observations.txt` preserves the full request-order output lines extracted from the suite XML.

The repository sets `org.gradle.logging.level=quiet`, so the Gradle console log records no task lines; `complete-suite.log` documents that setting and the executor-captured exit code. XML and checksums are the primary execution evidence.
