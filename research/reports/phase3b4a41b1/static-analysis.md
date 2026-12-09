# Static analysis

Normalized current task-baseline and final core Detekt XML each contain 272 findings; current `detektMain` contains 126. Identity comparison found zero new and zero removed finding identities. The required `./gradlew check` fails because `:core:detekt` reports inherited findings. It is not reported as a successful gate.

The existing `RegionalTerrainGenerator.generate` long-method identity changes LOC 957→963; cyclomatic 303 and cognitive 296 stay unchanged. Benchmark main metrics also increase within an existing finding identity due to permitted instrumentation. The test routing seam was structured without a new long-method identity. Full and main XML reports are retained under `metrics/`.

The normalized per-finding comparison is retained as `metrics/detekt-finding-identity-comparison.csv` (272 shared identities, 0 new, 0 removed). Per-file line counts and findings for all regionalstage sources are indexed in `metrics/regionalstage-complexity-inventory.csv`; the generator method metrics are recorded above.
