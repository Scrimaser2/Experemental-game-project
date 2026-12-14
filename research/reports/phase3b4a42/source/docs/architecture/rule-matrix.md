# Phase 3B.4a.1 architecture rule matrix

Status reflects executable evidence in this revision. A source scan, a focused test, or a written policy is not reported as proof of a different rule.

| Rule | Status | Executable evidence in this revision | Remaining gap |
|---|---|---|---|
| ARCH-001 package/module cycles | PARTIAL | Gradle project edges are restricted to an acyclic allowlist. | No logical package graph or cycle-path negative fixture. |
| ARCH-002 core excludes screens and launchers | PASS | Core main/research sources and compiled class files scanned; presentation references rejected. | Scan is scoped to the core boundary. |
| ARCH-003 no graphics types in authoritative domain objects | PARTIAL | Core compiled symbols are scanned for GDX/LWJGL and rendering references. | No explicit public-API signature fixture. |
| ARCH-004 runtime excludes research infrastructure | PASS | Direct and resolved production project components checked against module allowlist. | No isolated negative build fixture. |
| ARCH-005 streaming independent of concrete rendering | PASS | Core bytecode/reference boundary plus project dependency allowlist. | No dedicated streaming-package negative fixture. |
| ARCH-006 canonical terrain independent of camera/frame/LOD | PARTIAL | Terrain API and implementation are in core; profile-independent normal test added. | No semantic dependency analyzer/negative fixture. |
| ARCH-007 canonical collision independent of camera/render mesh | PARTIAL | Terrain query contract is core-owned. | No collision package rule or dedicated test fixture. |
| ARCH-008 infrastructure construction in composition roots | PARTIAL | Viewer world/streaming/scheduler construction moved to `TerrainViewerBootstrap`. | No static construction restriction; viewer screen still coordinates mesh/GPU policy. |
| ARCH-009 internal implementation package access | NOT_ENFORCED | Kotlin module visibility remains in effect. | No package API allowlist or negative compilation fixture. |
| ARCH-010 shared domain package direction | PARTIAL | Physical core isolation checks. | No logical package dependency graph. |
| ARCH-011 platform infrastructure isolation | PARTIAL | Gradle project allowlist separates desktop/Android from core. | No platform import scan/fixture across all production sources. |
| ARCH-012 production excludes test helpers | NOT_ENFORCED | Gradle production source sets are separate. | No dependency gate or negative fixture for test-only symbols. |
| ARCH-013 GPU resource ownership | PARTIAL | GPU work remains on desktop render path; CPU scheduler has bounded lifecycle tests. | GPU owner is still embedded in viewer screen; no GL lifecycle test. |
| ARCH-014 authoritative spatial configuration | PARTIAL | Influence radius is shared by chunk and surface configuration; non-default halo tests added. | Other world constants and consumers are not centrally verified. |
| ARCH-015 deterministic kernel inputs | NOT_ENFORCED | Existing deterministic tests remain. | No static clock/random/global-state rule or negative fixture. |
| ARCH-016 no graphics dependencies in core classpaths | PASS | Resolved core compile/runtime artifacts and JAR entries scanned. | No transitive dependency negative fixture. |
| ARCH-017 no graphics symbols in core contracts | PASS | Compiled core main/research bytecode scanned for framework and adapter symbols. | No standalone public-signature fixture. |
| ARCH-018 production excludes research module/packages | PASS | Resolved production project dependency components checked against allowlist. | No isolated negative build fixture. |
| ARCH-019 Gradle module direction | PASS | Direct and resolved project components checked on production compile/runtime configurations, including Android variants. | No checked-in negative Gradle fixture. |
| ARCH-020 framework-global access restrictions | PARTIAL | Core has no GDX/LWJGL symbols. | No approved-adapter allowlist for global framework calls in platform modules. |
| ARCH-021 GPU allocation/upload/disposal ownership | PARTIAL | Calls are on desktop render thread. | Calls have not been moved behind a dedicated resource owner; no ownership fixture. |
| ARCH-022 repository root layout | PASS | Root entry allowlist fails on unclassified paths; `benchmarks/` is the permanent, phase-independent performance infrastructure root. | No separate negative fixture. |
| ARCH-023 research output isolation | PARTIAL | Research runners and artifacts use research source/output locations. | No production runtime filesystem-output gate/fixture. |
| ARCH-024 actual graphics-free headless execution | NOT_RUN | Core tests execute in normal JVM test task. | No separate process/runtime-classpath evidence recorded for this revision. |
| ARCH-025 platform dependencies do not leak into reusable runtime | PARTIAL | Physical dependency allowlist and core bytecode isolation. | No explicit desktop/Android adapter leakage fixtures. |

The gate currently reports 8 PASS, 13 PARTIAL, 3 NOT_ENFORCED, and 1 NOT_RUN. These results do not establish full architectural acceptance.

## Phase 3B.4a.2 renderer-scoped evidence

The repository-wide statuses above remain separate. The renderer-specific check is partial, with executable evidence from :lwjgl3:terrainRendererArchitectureCheck:

| Scoped boundary | Result | Evidence | Remaining gap |
|---|---|---|---|
| Terrain screen GPU allocation/owner boundary | PASS | jdeps confirms no Mesh or concrete manager/adapter reference in screen bytecode; construction is injected from TerrainViewerCompositionRoot. | Other screen-level infrastructure rules are not exhaustively checked. |
| CPU scheduler desktop independence | PASS | jdeps scans compiled CpuTerrainMeshScheduler bytecode for lwjgl3 references. | Broader core/rendering package direction remains governed by ARCH-019. |
| GPU admission policy graphics independence | PASS | jdeps confirms TerrainGpuResourceManager bytecode has no LibGDX references; fake-device unit tests exercise policy without a GL context. | Driver behavior is not covered. |
| Renderer research isolation | PASS | jdeps checks TerrainRenderer class dependencies for research tooling. | No full renderer package-cycle analysis. |
| Negative fixture | PASS | Compiled TerrainMeshAllocationFixture deliberately references LibGDX Mesh; the same jdeps analyzer detects it. | Only this ownership violation has an executable negative fixture. |
| Scoped logical dependency cycles | NOT_ENFORCED | No class graph cycle assertion is implemented. | Add package graph cycle/path fixtures. |

## Phase 3B.4a.4.1c regional lake boundaries

The compiled `com.dungeonMaster.geography.regionalstage` scope also contains the lake orchestration stages. Existing automatic scope discovery and the regional-generation bytecode rules apply to every newly compiled stage; no per-class allowlist is used.

| Lake boundary | Enforcement | Evidence required |
|---|---|---|
| Lake stages do not depend on rendering, platform adapters, or research exporters | Existing regional-generation `jdeps` forbidden-dependency analysis and its compiled research negative fixture | `architectureCheck` output and discovered class count |
| Lake stages do not depend on `RegionalTerrainGenerator` | Existing regional-generation `jdeps` orchestration negative fixture | `architectureCheck` output |
| Snapshot/result publication does not depend on mutable lake preparation state | No mutable lake workspace is introduced; published routing workspace access remains checked by the existing publication boundary | Compiled scope analysis and result-stability tests |
| Spillway import mutation and conditional drainage recomputation retain one ordered owner | Runtime contract, not inferred from bytecode dependencies | Direct spillway feedback tests plus regional characterization |
| Shoreline selection and independent terrain flood remain distinct observations | Runtime contract, not inferred from architecture scanning | Shoreline and bathymetry orchestration tests |

These rules do not qualify physical lake geometry or close the deferred routing performance gate.
