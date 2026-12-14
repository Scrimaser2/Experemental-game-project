# Architecture negative fixtures

All fixtures run through the exact production analyzer and policy implementation
inside `:core:logicalDependencyArchitectureCheck` on every invocation. Compiled
Java fixture classes live only under ignored
`core/build/tmp/logical-dependency-fixtures/`; graph-algorithm unit tests are in
`tools/architecture/tests/test_package_graph.py` (15 tests, also run by the task).

| Fixture | Expected | Result |
|---|---|---|
| Acyclic A→B→C (`fixa/fixb/fixc`) | accepted | PASS |
| Two-package A↔B | rejected, diagnostic `fixa -> fixb -> fixa` | PASS (detected) |
| Three-package A→B→C→A | rejected, complete path `fixa -> fixb -> fixc -> fixa` | PASS (detected) |
| Acyclic diamond + disconnected component | accepted | PASS |
| Cycle with incoming/outgoing tails | only `{fixa, fixb}` is the SCC (`package-graph.json`) | PASS |
| Same-package collaborating classes | accepted under declared semantics | PASS |
| Multiple independent SCCs | both detected, stable order `[fixa,fixb]`, `[fixc,fixd]` | PASS |
| Nested class `Outer$Inner` crossing packages | cycle detected via the nested class edge (jdeps output asserted) | PASS |
| Empty inventory/scope | rejected (`empty-scope` + `missing-scope`) | PASS (detected) |
| Unresolved internal class (`EffectiveHydrologyGraphV1` absent from inventory) | rejected (`unresolved-internal`) | PASS (detected) |
| Lower-level contract consumed by two higher packages | accepted | PASS |
| Production policy: new class in `generation` → `geography` (fixture class not in any list) | rejected `forbidden-logical-dependency` | PASS (detected) |
| Production policy: new class in `geography` → `regionalstage` | rejected `forbidden-logical-dependency` | PASS (detected) |
| Production policy: class in unlisted `com.dungeonMaster.unlistedfixture` | rejected `unclassified-package` | PASS (detected) |
| Pre-correction production graph (baseline run) | rejected with real cycle + representative edges | PASS (detected; preserved in `raw/baseline/analyzer-gradle/`) |

Preserved legacy fixtures (unchanged semantics, updated FQCN where noted):
`:core:spatialStreamingArchitectureCheck` — forbidden research dependency,
published-result→mutable-workspace, regional-stage→`RegionalTerrainGenerator`
(new FQCN `…regionalstage.RegionalTerrainGenerator`; generator's own inner-class
self-references exempted, all other stage references still detected), global
hydrology→geography, geography→research, and the two-class cycle fixture;
`:core:deterministicKernelArchitectureCheck` — clock/random fixtures with seeded
control; `:lwjgl3:terrainRendererArchitectureCheck` — Mesh allocation and cycle
fixtures. All executed green/detected in the final runs.
