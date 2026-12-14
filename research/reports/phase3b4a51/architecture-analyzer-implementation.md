# Architecture analyzer implementation

Component: `tools/architecture/package_graph.py` (Python 3 stdlib only, following
the repository's existing Python verification precedent in `benchmarks/`), policy
in `tools/architecture/policy.json`, unit tests in
`tools/architecture/tests/test_package_graph.py` (15 tests).

## Separation of responsibilities

- **Extraction** (`parse_jdeps`): parses `jdeps -verbose:class -filter:none`
  output into (source, target) pairs; `not found` targets and internal
  (`com.dungeonMaster.*`) targets absent from the inventory are reported as
  unresolved-internal instead of being silently dropped. External references
  (JDK/Kotlin/third-party) are excluded from the internal graph but the full
  class-edge inventory is emitted.
- **Normalization**: inventory is authoritative from compiled class files
  (path-derived FQCN + exact package, including nested/synthetic/facade classes);
  production scope is the `:core` main source-set output only — research/test
  outputs are never mixed in, and main-source classes under the
  `terrainresearch` package name remain in scope.
- **Graph construction**: exact package graph (self-edges excluded by declared
  semantics) and logical graph via the policy mapping.
- **SCC detection**: iterative deterministic Tarjan; cycle path per SCC found by
  BFS inside the SCC so every hop is backed by a real class edge (the
  representative edges are emitted; no assembled pseudo-cycles).
- **Policy checking**: unclassified packages, missing required packages, empty
  scope, unresolved internals, forbidden logical edges (per class edge) and
  forbidden class edges.
- **Reporting**: `package-graph.json`, `violations.json`, `class-edges.csv`,
  `report.md` in the output directory; stdout summary; exit 1 on any violation.

## Gradle orchestration

`:core:logicalDependencyArchitectureCheck` in `core/build.gradle` depends on
`:core:classes`, generates the inventory and `jdeps` output from the fresh
compiled classes, runs the analyzer unit tests (`python3 -m unittest discover -s
tools/architecture/tests`), runs the compiled fixture suite through the same
analyzer (see `architecture-negative-fixtures.md`), then analyzes the production
graph and fails the build on violations. Wired into root `architectureCheck` and
Core `check`. There is no skip property in the acceptance path. Fixtures compile
only into ignored `core/build/tmp/logical-dependency-fixtures/`.

The analyzer was run against the pre-correction baseline before the boundary
correction and detected the known SCC (negative baseline preserved in
`raw/baseline/analyzer-gradle/`); no temporary exception was added.
