# Architecture rule implementation

## Existing mechanisms (audited, preserved)

| Mechanism | Location | What it actually proves |
|---|---|---|
| Gradle project direction | root `architectureCheck` | Direct and resolved project components on JVM and Android production compile/runtime configurations stay within the module allowlist |
| Core graphics isolation | root `architectureCheck` | Resolved core compile/runtime artifacts and JAR entries contain no LibGDX/LWJGL; core main+research sources and compiled constant pools contain no graphics or presentation references |
| Root layout | root `architectureCheck` | Root entries match the repository allowlist |
| Compiled scope analysis | `:core:spatialStreamingArchitectureCheck` | `jdeps` over automatically discovered compiled classes in spatial, streaming, regional provider, canonical terrain, global hydrology, geography and regional-generation scopes, with per-scope forbidden package rules |
| Publication boundary | `:core:spatialStreamingArchitectureCheck` | `RegionalRoutingResult` and `RegionalSnapshotAssembler` do not reference the mutable `RegionalRoutingWorkspace` |
| Negative fixtures | `:core:spatialStreamingArchitectureCheck` | Compiled fixtures for research coupling, workspace publication, orchestration dependency, logical cycle, global→geography and geography→research edges, analyzed by the same `jdeps` pipeline as production |
| Renderer ownership | `:lwjgl3:terrainRendererArchitectureCheck` | Compiled renderer scopes, GPU Mesh negative fixture, scheduler desktop independence, research isolation, logical cycle fixture |

No existing check was removed or weakened.

## Mechanisms added in this phase

| Rule | Mechanism | Positive evidence | Negative evidence |
|---|---|---|---|
| ARCH-015 | `:core:deterministicKernelArchitectureCheck` (`javap` invocation scan over 617 automatically discovered kernel classes) | Production scan: 0 wall-clock/random/random-identity references; seeded/injected/`nanoTime` control accepted | Compiled clock and random fixtures detected for every prohibited source |
| ARCH-024 | `:core:headlessRuntimeQualification` (separate JVM, verification-only `headlessTest` source set) | Real production world generation, conservative hydrology, graph, partition, contract and regional generation; runtime classpath self-check rejects graphics/research artifacts | Classpath check fails the process if a forbidden artifact appears; see `headless-runtime-verification.md` |

## Measured logical graph

`jdeps` over 617 compiled core main classes yields 8 packages and 13 package edges with one
non-trivial SCC (`geography` ↔ `geography.regionalstage`, 391 class references). Details and
cycle path: `architecture-dependency-graph.md`. This is recorded as an existing violation, not
excluded from the analysis.

## Remaining mechanism gaps

- No permanent logical-package cycle analyzer with acyclic/2-package/3-package fixtures.
- No public-API signature analyzer distinct from compiled reference scanning.
- No package API allowlist for internal implementation boundaries.
- No platform-adapter leakage fixtures beyond the module allowlist.
- No production test-helper reference fixture.
- GPU ownership is qualified by fake-device policy tests and `jdeps`; no real GL driver execution.
