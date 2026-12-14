# Architecture qualification matrix ARCH-001..ARCH-025

Source revision `1bcf1398add879d5164b49284aa1b6e21ba517f0` plus the working-tree changes of this
phase. Historical status is the previous `docs/architecture/rule-matrix.md` status. Current status
is independently justified from executable evidence in this phase; a rule is not marked PASS
because another rule passed.

Status distribution: **10 PASS, 13 PARTIAL, 2 NOT_ENFORCED**. (Historical: 8 PASS, 13 PARTIAL,
3 NOT_ENFORCED, 1 NOT_RUN.)

| Rule | Historical | Current | Enforced scope / mechanism | Positive evidence | Negative evidence | Remaining limitation |
|---|---|---|---|---|---|---|
| ARCH-001 package/module cycles | PARTIAL | PARTIAL | Gradle module DAG; measured `jdeps` package graph | Module direction check passes; package graph built (8 packages, 13 edges) | Existing cycle fixture for two classes detected | One real SCC `geography` ↔ `regionalstage` (391 references) and no permanent package-cycle analyzer with acyclic/2-/3-package fixtures |
| ARCH-002 core excludes screens/launchers | PASS | PASS | Core main+research source and bytecode scan | 130 source files, 834 classes, no presentation references | Prohibited reference regex in same scan | Scan scoped to core |
| ARCH-003 no graphics types in domain objects | PARTIAL | PARTIAL | Core compiled symbol scan | No GDX/LWJGL symbols in core bytecode | Same scan | No explicit public-API signature fixture |
| ARCH-004 runtime excludes research infrastructure | PASS | PASS | Direct and resolved production project components | Module allowlist passes | No isolated negative build fixture | Fixture gap |
| ARCH-005 streaming independent of concrete rendering | PASS | PASS | Streaming `jdeps` scope (36 classes) + project allowlist | Scope scan passes | No dedicated streaming negative fixture | Same as historical |
| ARCH-006 canonical terrain independent of camera/frame/LOD | PARTIAL | PARTIAL | Core ownership + profile-independent tests | Canonical terrain scope (21 classes) graphics-free; existing profile tests | No semantic dependency analyzer | Behavioral independence not exhaustively proved |
| ARCH-007 canonical collision independent of camera/render mesh | PARTIAL | PARTIAL | Terrain-query contract in core | Scope scan | No collision package rule | No complete collision subsystem exists; only the implemented boundary is qualified |
| ARCH-008 infrastructure construction in composition roots | PARTIAL | PARTIAL | Composition-root bootstrap exists | Viewer world/streaming/scheduler in `TerrainViewerBootstrap` | No static construction restriction | Screen still coordinates mesh/GPU policy |
| ARCH-009 internal implementation package access | NOT_ENFORCED | NOT_ENFORCED | Kotlin module visibility only | - | No package API fixture | No logical package API allowlist |
| ARCH-010 shared domain package direction | PARTIAL | PARTIAL | Measured package graph | `generation` has no geography dependency; one-way geography → generation | No permanent direction rule with fixtures | `geography` ↔ `regionalstage` SCC unresolved |
| ARCH-011 platform infrastructure isolation | PARTIAL | PARTIAL | Gradle project allowlist | Module direction passes | No platform import scan/fixture | Adapter leakage fixtures missing |
| ARCH-012 production excludes test helpers | NOT_ENFORCED | NOT_ENFORCED | Gradle source-set separation | Production does not compile against test configurations | No negative fixture | No compiled production test-helper reference gate |
| ARCH-013 GPU resource ownership | PARTIAL | PARTIAL | Fake-device policy tests + `jdeps` | GPU manager bytecode is graphics-independent; policy tests pass | Renderer negative fixture | GPU owner embedded in viewer screen; no GL lifecycle test |
| ARCH-014 authoritative spatial configuration | PARTIAL | PARTIAL | Shared influence radius + non-default halo tests | Tests pass | No centralized consumer verification | Other constants not centrally verified |
| ARCH-015 deterministic kernel inputs | NOT_ENFORCED | PASS | `:core:deterministicKernelArchitectureCheck` (`javap` invocation scan, 617 classes) | 0 forbidden references in production kernels | Clock and random fixtures detected; seeded/injected/`nanoTime` control accepted | Mutable global state and implicit environment config not exhaustively detected |
| ARCH-016 no graphics dependencies in core classpaths | PASS | PASS | Resolved core compile/runtime artifacts and JAR entries | No graphics artifacts or class entries | No transitive negative fixture | Fixture gap |
| ARCH-017 no graphics symbols in core contracts | PASS | PASS | Compiled core main+research bytecode | No framework/presentation symbols | Same scan | No standalone signature fixture |
| ARCH-018 production excludes research modules/packages | PASS | PASS | Resolved production project components | Allowlist passes | No isolated negative build fixture | Fixture gap |
| ARCH-019 Gradle module direction | PASS | PASS | Direct and resolved production configurations incl. Android | Direction matches | No checked-in negative Gradle fixture | Fixture gap |
| ARCH-020 framework-global access restrictions | PARTIAL | PARTIAL | Core has no GDX/LWJGL symbols | Core scope | No approved-adapter allowlist | Global framework calls in platform modules not invocation-audited |
| ARCH-021 GPU allocation/upload/disposal ownership | PARTIAL | PARTIAL | Desktop render path + fake-device tests | Calls are on the render thread | Renderer Mesh fixture | Calls not behind a dedicated resource owner; no thread-affinity evidence beyond policy |
| ARCH-022 repository root layout | PASS | PASS | Root entry allowlist | Entries match | No separate negative fixture (allowlist fails by construction) | Fixture gap |
| ARCH-023 research output isolation | PARTIAL | PARTIAL | Research runners write to research locations | Existing research execution | No runtime negative fixture | No production filesystem-output gate |
| ARCH-024 actual graphics-free headless execution | NOT_RUN | PASS | `:core:headlessRuntimeQualification` separate JVM, production runtime classpath | Adoptium 21.0.6, graphics-free classpath, world/hydrology/graph/partition/contract/region 0,0 PASS, fingerprint `7d4dcedb...` | Launcher rejects graphics/research artifacts on classpath | No renderer/GPU driver execution (separate rule scope) |
| ARCH-025 platform dependencies do not leak into reusable runtime | PARTIAL | PARTIAL | Physical dependency allowlist + core bytecode isolation | Core is platform-free | No desktop/Android adapter leakage fixtures | Fixture gap |

## Matrix integrity notes

- ARCH-015 and ARCH-024 are the only new PASS results; both have executable positive and negative
  evidence recorded in this phase.
- ARCH-001 is not marked PASS despite the passing Gradle gate: the logical package graph contains
  a real cycle, recorded in `architecture-dependency-graph.md`.
- Rules marked PARTIAL retain explicit gaps; no status was upgraded by expanded wording.
