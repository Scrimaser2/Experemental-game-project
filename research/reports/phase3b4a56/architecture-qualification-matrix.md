# Architecture qualification matrix ARCH-001..ARCH-025 (Phase 3B.4a.5.6)

This is the single matrix for the 25 rules. The original statement and the full-rule status are
the parent Phase 3B.4a.5 contract (section 105 of its specification, `docs/architecture/rule-matrix.md`,
`research/reports/phase3b4a5/architecture-qualification-matrix.md`); the subphase columns are the
later scoped evidence. The 5.6 revision adds no architecture analyzer, so no full-rule status
changes here. The recorded full-rule distribution is **12 PASS / 13 PARTIAL / 0 NOT_ENFORCED**
(25 unique rows; `ARCH-015` is the row omitted by the 5.5 handoff and restored here).

Two status vocabularies are kept apart on purpose:

- **Rule status** (project scale): `PASS`, `PARTIAL`, `NOT_ENFORCED`.
- **Run result** of a given command in this revision: `PASS`, `FAIL`, `BLOCKED`, `NOT_RUN`.

A `PARTIAL` rule can have a `PASS` run result for its enforced scope, and a `PASS` rule with a
`FAIL` gate in a given run is a regression, not a quieter status.

## How to read a row

- **Analyzed scope**: which modules, variants and source sets the executable check actually covers.
- **Analysis object**: classes, bytecode, resolved dependency graph, source files or runtime process.
- **Launch point**: the task/command that reaches the check from root `check`
  (`architectureCheck` is a dependency of every subproject `check`).
- **Positive / negative example**: what the same analyzer accepts and what it rejects. A rule with
  no negative fixture is marked explicitly; a compile error, wrong classpath or absent input is
  never counted as a rule firing.
- **Blind spot**: a concrete violation that would still pass today. This is why the full status is
  not promoted.
- **Raw evidence**: the committed report carrying the run output for that rule.

## Matrix

| Rule | Original statement | Full status | Analyzed scope | Analysis object | Launch point | Implementation path |
|---|---|---|---|---|---|---|
| ARCH-001 | Package/module cycles must not exist. | PASS | All compiled production modules (core main, rendering, lwjgl3, research execution, Android debug+release separately, combined union with Android debug as representative) | Exact and logical package graphs over compiled class references | `:core:logicalDependencyArchitectureCheck`, `repositoryGraphArchitectureCheck` (root `architectureCheck`) | `tools/architecture/package_graph.py`, `tools/architecture/policy.json`, `core/build.gradle:1186`, `build.gradle:186` |
| ARCH-002 | `core` excludes screens and launchers. | PASS | Core main+research sources and compiled production outputs | Source regex and constant-pool symbols | Root `architectureCheck` `doLast` | `build.gradle:117-143` |
| ARCH-003 | Authoritative domain objects carry no graphics types. | PASS | Core main public contracts | Classfile descriptors, generic signatures, superclass, annotations | `:core:internalApiArchitectureCheck` | `tools/architecture/bytecode_checks.py`, `signature-policy.json`, `core/build.gradle:564` |
| ARCH-004 | Runtime excludes research infrastructure. | PASS | Production resolved components of every module | Resolved Gradle component graph | `moduleResolutionArchitectureCheck` | `tools/architecture/module_resolution_check.py`, `module-policy.json`, `build.gradle:388` |
| ARCH-005 | Streaming is independent of concrete rendering. | PASS | `spatial` and `runtime.streaming` compiled scopes | jdeps class references | `:core:spatialStreamingArchitectureCheck` | `core/build.gradle:68` |
| ARCH-006 | Canonical terrain is independent of camera, frame and LOD. | PARTIAL | Canonical terrain scope (22 classes) is graphics-free; profile-independent normal tests exist | Compiled dependencies plus behavioural tests; no semantic data-flow analysis | `:core:spatialStreamingArchitectureCheck`, `:core:test` | `core/build.gradle:68`, terrain tests |
| ARCH-007 | Canonical collision is independent of camera and render mesh. | PARTIAL | Terrain query contract in core; no complete collision subsystem exists | Compiled dependencies of the implemented boundary | `:core:spatialStreamingArchitectureCheck` (canonicalTerrain scope) | `core/build.gradle:68` |
| ARCH-008 | Infrastructure is constructed only in composition roots. | PARTIAL | Viewer bootstrap and composition-root inventory | Source ownership review; no static construction restriction | `:lwjgl3:terrainRendererArchitectureCheck` (renderer scoped) | `lwjgl3/build.gradle:279`, `TerrainViewerBootstrap` |
| ARCH-009 | Internal implementation packages are not consumed across owners. | PARTIAL | Core production classes; derived internal families (geography, regionalstage, generation, spatial, runtime.streaming, runtime.terrain) | Internal declaration inventory plus CONSTANT_Class consumption and signature leakage | `:core:internalApiArchitectureCheck` | `tools/architecture/internal_inventory.py`, `internal-boundary-policy.json`, `core/build.gradle:564` |
| ARCH-010 | Shared domain packages follow the declared direction. | PARTIAL | Core logical policy; other modules use exact packages and the module DAG | Logical package graph and declared directions | `:core:logicalDependencyArchitectureCheck`, `repositoryGraphArchitectureCheck` | `tools/architecture/policy.json`, `package_graph.py` |
| ARCH-011 | Platform infrastructure stays isolated from reusable runtime. | PARTIAL | Core boundary fully; platform-module internals only partially | jdeps references, signature policy, module DAG | `:core:internalApiArchitectureCheck`, `architectureCheck` | `platform-boundary-policy.json`, `core/build.gradle:564`, `build.gradle:117` |
| ARCH-012 | Production excludes test helpers. | PASS | 7 production scopes (1185 classes at 5.5) against derived test/verification identities; source sets and resolved classpaths | Bytecode references, binary identities, packaging content | `:core:productionTestIsolationArchitectureCheck` | `core/build.gradle:862` |
| ARCH-013 | GPU resources have one owner for allocation, use and disposal. | PARTIAL | Desktop render path; CPU scheduler and GPU policy tests | Source ownership, fake-device tests; no GL lifecycle fixture | `:lwjgl3:terrainRendererArchitectureCheck`, `:rendering:test` | `lwjgl3/build.gradle:279`, `rendering/src/test/.../TileResolverOwnershipTest.kt` |
| ARCH-014 | Authoritative spatial configuration is shared, not duplicated. | PARTIAL | Influence radius shared by chunk and surface configuration; halo tests | Source constants and tests; no central consumer registry | `:rendering:test` | terrain configuration sources |
| ARCH-015 | Deterministic kernels exclude clock, random and global mutable inputs. | PARTIAL | Core main kernel classes (708 at 5.5) | Member-aware classfile invocation scan (`javap`) | `:core:deterministicKernelArchitectureCheck` | `tools/architecture/bytecode_checks.py`, `deterministic-policy.json`, `core/build.gradle:308` |
| ARCH-016 | Core classpaths carry no graphics dependencies. | PASS | Core compile/runtime classpaths and JAR entries | Resolved artifacts and archive entries | Root `architectureCheck` `doLast`, `moduleResolutionArchitectureCheck` | `build.gradle:117-143` |
| ARCH-017 | Core contracts carry no graphics symbols. | PASS | Core main+research production bytecode | Constant-pool symbols and public signatures | Root `architectureCheck` `doLast`, `:core:internalApiArchitectureCheck` | `build.gradle:117-143`, `core/build.gradle:564` |
| ARCH-018 | Production excludes research modules/packages. | PASS | Production resolved components | Resolved Gradle component graph | `moduleResolutionArchitectureCheck` | `tools/architecture/module_resolution_check.py` |
| ARCH-019 | Gradle module direction matches the declared DAG. | PASS | Direct and resolved production configurations, JVM and Android | Resolved project components | Root `architectureCheck` `doLast`, `moduleResolutionArchitectureCheck` | `build.gradle:117-143`, `module-policy.json` |
| ARCH-020 | Framework globals are reachable only from approved places. | PARTIAL | Core (no GDX/LWJGL symbols); platform modules not invocation-audited | Constant-pool scan for core only | Root `architectureCheck` `doLast` | `build.gradle:117-143` |
| ARCH-021 | GPU allocation, upload, replacement and disposal have one owner. | PARTIAL | Desktop render thread; GPU admission policy tests | Source ownership and policy tests; no native upload fixture | `:lwjgl3:terrainRendererArchitectureCheck`, `:rendering:test` | `lwjgl3/build.gradle:279` |
| ARCH-022 | Repository root layout matches the documented layout. | PASS | Real repository root; synthetic layout fixtures | Root entry allowlist | `architectureCheck` `doLast`, `moduleResolutionArchitectureCheck` | `tools/architecture/module_resolution_check.py`, `module-policy.json` |
| ARCH-023 | Research output stays out of production runtime paths. | PARTIAL | Research runners and artifact locations | Module layout and source ownership; no runtime filesystem gate | `architectureCheck` (layout), research execution | `module-policy.json` |
| ARCH-024 | Graphics-free headless production execution actually runs. | PASS | Core production generation in a separate pinned JVM | Runtime classpath entries and process output | `:core:headlessRuntimeQualification` | `core/build.gradle:1072` |
| ARCH-025 | Platform dependencies do not leak into reusable runtime. | PARTIAL | Core boundary fully; adapter-module internals partially | jdeps references and signature policy | `:core:internalApiArchitectureCheck`, `architectureCheck` | `platform-boundary-policy.json`, `core/build.gradle:564` |

## Positive evidence, negative evidence and blind spots per rule

### ARCH-001 package/module cycles - PASS

- **Positive**: combined production graph 816 classes / 12 exact packages / 30 edges, 0 exact and
  0 logical SCCs (5.5); per-module scopes nonempty. 5.6 re-runs the unchanged gate.
- **Negative**: same-package cross-layer, two-package and three-package logical cycle fixtures,
  cycle-with-tails and multiple-SCC fixtures are rejected; pre-correction `geography` ↔
  `regionalstage` SCC was detected by the same analyzer before the boundary correction.
- **Diagnostic**: `ARCH-001/010 <scope> graph violations (full report: ...)` from
  `build.gradle:342`; nonzero task exit fails `architectureCheck`.
- **Blind spot**: dynamically loaded classes and code generated at runtime are outside the
  compiled-output scope; a cycle between classes in modules not on the analyzed production
  outputs would not be seen.

### ARCH-002 core excludes screens/launchers - PASS

- **Positive**: 229 core source files (5.5) and production class files contain no presentation
  reference; the scan runs inside `architectureCheck`.
- **Negative**: the forbidden reference regex is the same one used for detection; a core source
  importing `com.dungeonMaster.MenuScreen` or `com.badlogic.gdx` fails. There is no separate
  isolated negative build fixture.
- **Diagnostic**: `ARCH-002/016 forbidden framework or presentation references in core: [...]`.
- **Blind spot**: the scan is scoped to the core boundary; a presentation class added outside core
  is out of this rule's domain.

### ARCH-003 no graphics types in domain objects - PASS

- **Positive**: all Core-main public contracts have clean descriptors, generic signatures and
  superclasses.
- **Negative**: direct field, nested generic `Map<String,List<Mesh>>` and inherited `Mesh`
  superclass fixtures are rejected by the same analyzer.
- **Diagnostic**: `ARCH-003 ...` signature-policy violation from `bytecode_checks.py`.
- **Blind spot**: private implementation details are governed by ARCH-017's bytecode scan, not by
  this public-contract rule.

### ARCH-004 runtime excludes research - PASS

- **Positive**: resolved production components of all five modules match the allowlist.
- **Negative**: isolated Gradle fixture resolving `:research` is rejected with `ARCH-019`
  (research is not a production direction); research execution scope is analyzed as a consumer
  only.
- **Diagnostic**: `ARCH-019 forbidden ... project dependencies ...` /
  `forbidden transitive ... project components`.
- **Blind spot**: a dynamically loaded research JAR at runtime is outside resolved components.

### ARCH-005 streaming independent of rendering - PASS

- **Positive**: `spatial` (74 classes) and `runtime.streaming` (36) jdeps scopes are green.
- **Negative**: `ForbiddenStreamingPlatformFixture` is compiled and rejected by the same scope
  analyzer.
- **Diagnostic**: scope-specific jdeps forbidden-dependency message.
- **Blind spot**: reflection or service loading of a renderer type would not appear as a class
  reference.

### ARCH-006 canonical terrain independent of camera/frame/LOD - PARTIAL

- **Positive**: canonical terrain scope (22 classes) has no desktop renderer dependency;
  profile-independent normal tests pass.
- **Negative**: none that injects a camera, frame time or LOD into height computation.
- **Blind spot**: a terrain height helper that reads a camera or frame value through a field
  supplied by a non-terrain package would still pass; there is no semantic dependency analyzer.
- **Why not PASS**: behavioural independence is not exhaustively proved.

### ARCH-007 canonical collision independent of render mesh - PARTIAL

- **Positive**: the implemented terrain query contract is core-owned and graphics-free.
- **Negative**: none; the collision subsystem does not exist.
- **Blind spot**: nothing yet enforces a future collision package against camera or render mesh.
- **Why not PASS**: no collision package rule or dedicated fixture; creating physics only to pass
  is explicitly out of contract.

### ARCH-008 infrastructure construction in composition roots - PARTIAL

- **Positive**: viewer world/streaming/scheduler construction lives in `TerrainViewerBootstrap`.
- **Negative**: renderer gate fixtures preserved; no fixture for a factory or indirect construction
  outside a composition root.
- **Blind spot**: a screen or action that constructs a GPU resource directly (or via a factory)
  outside the composition root would pass; there is no static construction restriction.

### ARCH-009 internal implementation package access - PARTIAL

- **Positive**: Core scoped PASS over derived internal families; production 617-708 classes clean.
- **Negative**: external workspace consumer, new-stage consumer, nested leak, signature leak,
  Kotlin-internal external consumer, geography/spatial internal external fixtures are rejected;
  publication-workspace fixture rejected.
- **Diagnostic**: `ARCH-009 ...` messages from `core/build.gradle:564` and the shared analyzer.
- **Blind spot**: internals of adapter modules (rendering, lwjgl3), internal functions/properties,
  and research-only APIs remain unclassified, so an internal type in `rendering` consumed from
  `lwjgl3` would pass.

### ARCH-010 shared domain package direction - PARTIAL

- **Positive**: Core logical policy is clean (generation ↛ geography; geography ↛ regionalstage;
  stage ↛ orchestrator) and the repository exact-package graph has 0 SCCs.
- **Negative**: production-policy fixtures for forbidden generation→geography,
  geography→regionalstage and stage→orchestrator edges are detected.
- **Blind spot**: non-Core modules have identity layers only; a logical direction violation between
  packages of `rendering`/`lwjgl3` would pass.

### ARCH-011 platform infrastructure isolation - PARTIAL

- **Positive**: Core boundary is clean; reusable-runtime control is accepted.
- **Negative**: desktop (`TerrainViewerLauncher`) and Android (`AndroidLauncher`,
  `android.os.Bundle`) leak fixtures are rejected.
- **Blind spot**: mutual/internal framework usage between platform modules is not covered, so a
  portably-scoped adapter importing `com.badlogic.gdx.backends.lwjgl3` internals could pass.
- **Why not PASS**: platform-module internals were reserved for later phases and remain
  unqualified.

### ARCH-012 production excludes test helpers - PASS

- **Positive**: 1185 production classes across 7 scopes vs 147 derived test/verification-only
  identities (5.5); production classpaths and packaged content clean.
- **Negative**: production-like helper reference, missing test-only symbol, neutral archive helper
  and isolated transitive-test Gradle fixture are rejected.
- **Blind spot**: minified/packaged Android artifacts and dynamically loaded code are explicitly
  unqualified.
- **Run result**: the 5.3 independent audit downgraded it pending clean standalone coverage; the
  clean standalone proof re-earned it. That history is preserved, not rewritten.

### ARCH-013 GPU resource ownership - PARTIAL

- **Positive**: GPU manager bytecode is graphics-independent with fake-device policy tests;
  `TileResolverOwnershipTest` proves the allocated map is disposed exactly once on failure and
  the borrowed atlas is never disposed; `TilePainterWitnessTest` addresses seven rendering
  groups.
- **Negative**: renderer Mesh fixture preserved. No fixture for a borrower disposing an owned
  texture or a double dispose at GL level.
- **Blind spot**: a class that borrows a texture and disposes it early, or a double native dispose,
  could pass because no GL lifecycle fixture observes handles.
- **Why not PASS**: owner/borrower table for texture, batch, shader, atlas, Pixmap and mesh is not
  executable end-to-end.

### ARCH-014 authoritative spatial configuration - PARTIAL

- **Positive**: influence radius is shared by chunk and surface configuration; non-default halo
  tests pass.
- **Negative**: none.
- **Blind spot**: another world constant duplicated between generator and consumer and edited on
  one side would pass; no central consumer registry verifies parameters.

### ARCH-015 deterministic kernel inputs - PARTIAL

- **Positive**: 708 compiled kernel classes scanned; seeded, injected and declared-instrumentation
  controls accepted; `nanoTime` owners are method-site attributed; kernel-scope completeness is
  asserted.
- **Negative**: Java and Kotlin unseeded random, `Random.Default`, implicit shuffle, clocks,
  environment/properties, SecureRandom/UUID factories and mutable static/static-final globals are
  detected with originating members.
- **Blind spot**: a helper that reads wall-clock time indirectly through an injected function
  implementation, reflected/dynamic input sources, or rendering mesh-building determinism are not
  covered; there is no data-flow taint proof. Legal telemetry is not distinguished from
  result-affecting use by the scan alone (behavioural determinism tests remain authoritative).

### ARCH-016 no graphics dependencies in core classpaths - PASS

- **Positive**: core compile/runtime resolved artifacts and JAR entries contain no GDX/LWJGL.
- **Negative**: isolated transitive-graphics Gradle fixture is rejected (`ARCH-016`).
- **Blind spot**: none demonstrated for resolved classpaths; a shadowed dynamically-loaded JAR is
  out of scope.

### ARCH-017 no graphics symbols in core contracts - PASS

- **Positive**: 1076 compiled core production class files (5.5) clean in constant pool.
- **Negative**: direct, generic and inherited signature fixtures rejected.
- **Blind spot**: reflection strings assembled at runtime are not constant-pool symbols.

### ARCH-018 production excludes research - PASS

- **Positive**: resolved production component graph clean.
- **Negative**: isolated `:research` dependency fixture rejected.
- **Blind spot**: dynamic loading, as with ARCH-004.

### ARCH-019 Gradle module direction - PASS

- **Positive**: all production compile/runtime graphs match the declared DAG, including Android debug/release.
- **Negative**: isolated forbidden-edge Gradle fixture rejected; accepted directed fixture accepted.
- **Blind spot**: none for declared configurations.

### ARCH-020 framework-global access restrictions - PARTIAL

- **Positive**: Core has no GDX/LWJGL symbols, so no framework global is reachable from reusable runtime.
- **Negative**: none for platform modules.
- **Blind spot**: `Gdx.gl`/`Gdx.files` calls from a forbidden logic class inside a platform module
  (or through an alias/helper) are not invocation-audited; there is no approved-adapter allowlist.

### ARCH-021 GPU allocation/upload/disposal ownership - PARTIAL

- **Positive**: GPU calls are on the desktop render thread; policy tests are graphics-free.
- **Negative**: renderer Mesh fixture detects an ownership violation in bytecode.
- **Blind spot**: a native upload issued from a non-owner class on the render thread would pass;
  CPU fakes do not prove native upload, and the 3D terrain viewer still has no bounded runtime
  scenario.

### ARCH-022 repository root layout - PASS

- **Positive**: real root matches the committed allowlist.
- **Negative**: synthetic root with an unclassified entry is rejected; valid synthetic layout is accepted.
- **Blind spot**: none for root entries; nested layout is not this rule's object.

### ARCH-023 research output isolation - PARTIAL

- **Positive**: research runners and artifacts live in research source/output locations.
- **Negative**: none at runtime.
- **Blind spot**: a production runtime path writing files from research code would pass; no
  filesystem-output gate exists.

### ARCH-024 graphics-free headless execution - PASS

- **Positive**: production world generation, hydrology, graph, partition, contract and region 0,0 run
  in a separate graphics-free JVM (Adoptium 21.0.6); fingerprint
  `7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1`.
- **Negative**: wrong pin, graphics JAR, neutral-named Android/research/test archives and unreadable
  archive are each detected in their own JVM; a permitted neutral archive is accepted.
- **Blind spot**: core production generation only; no GPU driver or renderer execution (that is a
  different rule scope).

### ARCH-025 platform dependencies do not leak into reusable runtime - PARTIAL

- **Positive**: Core platform-boundary and signature policies are clean; module DAG is correct.
- **Negative**: desktop and Android leak fixtures rejected at the Core boundary.
- **Blind spot**: a platform type leaking through a public generic signature of an adapter module
  (rendering/lwjgl3) would pass; adapter internals remain unqualified.
- **Difference from ARCH-011**: 011 owns whether platform infrastructure stays out of reusable
  runtime; 025 owns whether platform types leak through reusable APIs and runtime classpaths.

## Graph control points (this revision)

| Scope | Classes | Exact packages | Package edges | Exact SCCs | Logical SCCs |
|---|---:|---:|---:|---:|---:|
| core | 708 | 8 | 13 | 0 | 0 |
| rendering | 41 | 10 | 3 | 0 | 0 |
| lwjgl3 | 49 | 11 | 8 | 0 | 0 |
| research (execution scope) | 17 | 10 | 6 | 0 | 0 |
| android-debug | 1 | 11 | 1 | 0 | 0 |
| android-release | 1 | 11 | 1 | 0 | 0 |
| **combined** (android:debug representative) | **816** | **12** | **30** | **0** | **0** |

Baseline 5.4.4 was 813 / 12 / 30; the +3 are the 5.5 renderer painting helpers
(`TerrainTilePainter`, `MaterialTilePainter`, file facade). No package or edge changed. 5.6 adds
test-only code and tools, so the graph is expected to stay 816; the 5.6 run output is the authority
for that expectation.

## Run results in this revision

| Command | Result | Evidence |
|---|---|---|
| `./gradlew architectureCheck --rerun-tasks --no-build-cache --continue --no-daemon` | **exit 0** | `raw/verification/battery-logs/10-architecture-check.{stdout,stderr}.log`, `.meta.txt` |
| `./gradlew check --rerun-tasks --no-build-cache --continue --no-daemon` | **exit 0** | `raw/verification/battery-logs/11-root-check.*` |
| `./gradlew ...detekt... --rerun-tasks --no-build-cache --continue` (7 scopes) | **exit 0**, every XML 0 findings | `raw/verification/detekt-final/` |

Every negative probe above is a deliberate forbidden fixture compiled/run by the same task; none is
an accidental compile error. No allowlist was extended in 5.6.

## Status distribution

- PASS (12): ARCH-001, 002, 003, 004, 005, 012, 016, 017, 018, 019, 022, 024.
- PARTIAL (13): ARCH-006, 007, 008, 009, 010, 011, 013, 014, 015, 020, 021, 023, 025.
- NOT_ENFORCED (0).
- Total: 25.

The parent Phase 3B.4a.5 remains `PARTIALLY_ACCEPTED`; this matrix changes no full-rule status.
