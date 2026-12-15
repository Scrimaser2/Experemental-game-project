# Architecture negative/positive fixtures inventory

All fixtures are compiled in temporary build directories and evaluated by
the **same** analyzer, policy machinery and Gradle tasks as production.
Fixture failure to compile is treated as a task failure, never as detection.
Counts below are scenario counts by category, kept separate (never summed
into "functional tests").

## Analyzer unit tests (Python, `tools/architecture/tests/`)

30 tests PASS: 25 in `test_package_graph.py` (15 pre-existing + 10 AUD-51
regressions: logical SCC same-package, 3-layer logical cycle + acyclic
counterpart, mixed override classification, coverage manifest
missing/ghost/isolated, source-not-in-inventory, unresolved external vs
expected-external classification, jdeps archive-header/not-found parsing,
invalid policy, coverage-module scoping, duplicate/malformed inventory) and
5 in `test_module_resolution.py` (allowed direction, forbidden research
project, transitive test artifact, graphics-free gating, root layout).

## Compiled graph fixtures (`:core:logicalDependencyArchitectureCheck`)

20 scenarios PASS: acyclic; two-cycle; three-cycle; diamond (with isolated
class); cycle-with-tails (only cyclic packages in SCC); same-package
collaboration (accepted); multiple SCCs (stable order); lower-contract
consumed by multiple uppers; nested-class cycle (real `Outer$Inner` edge);
**logical-same-package-cycle** (AUD-51-01: exact 0, logical 1, rejected);
**logical-acyclic** (accepted); **logical-three-cycle** (path verified);
**mixed-unclassified** (AUD-51-04); **coverage-ghost** (AUD-51-02);
**duplicate-inventory** (AUD-51-02); **unresolved-external** (AUD-51-03);
**unresolved-expected-external** (recorded, accepted); empty-scope;
unresolved-internal; production-generation-forbidden;
production-geography-forbidden; production-unlisted-package.

## Deterministic-kernel fixtures (`:core:deterministicKernelArchitectureCheck`, ARCH-015)

Java: forbidden fixture detected for Math.random, UUID.randomUUID, unseeded
`Random()`, ThreadLocalRandom, currentTimeMillis/Instant.now, getenv,
getProperty, SecureRandom, unseeded `Collections.shuffle`, undeclared
`nanoTime` branch, mutable static field, static-final mutable list/array —
each reported with originating class and member. Accepted: seeded Random/
SplittableRandom, injected seed, seeded shuffle, `static final` constant,
instance-owned workspace list. Declared-instrumentation fixture accepted
only under a policy declaring that owner; identical undeclared `nanoTime`
class rejected under both policies.
Kotlin: `Random.nextInt()`, implicit `list.shuffled()`, `list.random()`
detected as Kotlin default random; `Random(42L)` and `shuffled(Random(7L))`
accepted.

## Internal-boundary / signature / platform fixtures (`:core:internalApiArchitectureCheck`, ARCH-009/003/011/017/025)

Accepted: documented entrypoint consumer (`RegionalTerrainGenerator`),
internal collaborator in regionalstage, geography-internal collaborator in
runtime.terrain, public-contract consumer, Kotlin internal collaborator,
domain-only signature, reusable-runtime control.
Rejected: external workspace consumer, consumer of a newly compiled
unlisted regionalstage class, nested-class workspace leak, public-signature
workspace leak, publication-class (`RegionalRoutingResult`) workspace
fixture, geography-internal external consumer, spatial-internal external
consumer, Kotlin external consumer of an internal stage, direct graphics
field, nested generic graphics field, inherited graphics superclass,
desktop adapter leak (`TerrainViewerLauncher`), streaming→rendering leak,
Android adapter leak (`AndroidLauncher`), `android.os.Bundle` signature leak.

## Production test-isolation fixtures (`:core:productionTestIsolationArchitectureCheck`, ARCH-012)

Rejected: production-like class referencing a real test-only class
(`ChunkStreamingTest`), the same bytes scanned without the test classpath
attached (missing-symbol case), the forbidden class packaged into a
neutrally named JAR (detected after extraction by class identity).
Accepted: production-contract consumer; historically named production class
consumer (`terrainresearch.RegionalRiverMetrics` from main).

## Isolated Gradle resolution fixtures (`moduleResolutionArchitectureCheck`)

Separate offline fixture builds resolved through the same Gradle API and
evaluated by the same tool: forbidden `:research` project edge rejected
(ARCH-019/004/018 mechanism); transitive JUnit artifact via a helper
project rejected (ARCH-012); transitive gdx artifact on a graphics-free
classpath rejected (ARCH-016); declared-direction control accepted.
Root-layout fixtures: valid synthetic layout accepted; unclassified entry
rejected (ARCH-022).

## Headless controls (ARCH-024, separate JVMs)

Detected: wrong pinned fingerprint; graphics JAR entry; neutral-named
Android archive; neutral-named research archive; neutral-named test
archive; unreadable archive. Accepted: permitted neutral archive with the
pinned default still PASS.

## Preserved pre-existing fixtures

Spatial/streaming forbidden-edge fixtures (research, workspace publication,
orchestration, cycle, generation→geography, geography→research) and the
renderer Mesh/cycle fixtures continue to pass unchanged inside their gates.
