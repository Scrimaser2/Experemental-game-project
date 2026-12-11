# Architecture verification

## Core architecture

`./gradlew architectureCheck` passed. It also ran `:core:spatialStreamingArchitectureCheck` over the dynamically discovered `regionalstage` package.

| Scope | Compiled production JVM classes |
|---|---:|
| Spatial | 74 |
| Streaming | 36 |
| Regional provider | 2 |
| Canonical terrain | 21 |
| Regional generation | 119 |

The regional scope includes the lake stages and the two new sampler/resolver seams. No forbidden dependency to renderer/platform APIs, the main generator, or research exporters was found. The four existing negative fixture categories were detected: forbidden research dependency, mutable routing workspace publication dependency, stage-to-orchestrator dependency, and logical dependency cycle. The existing publication rule inspects `RegionalRoutingResult` and `RegionalSnapshotAssembler` for `RegionalRoutingWorkspace`; it is not a universal proof against every mutable lake alias.

The gate also passed module dependency direction, core classpath/bytecode graphics isolation and root layout. Its task definition automatically includes new compiled classes under `geography/regionalstage`.

## Renderer architecture

Because `./gradlew check` stopped at Core Detekt, the existing `:lwjgl3:terrainRendererArchitectureCheck` was executed separately and passed. It detected the unlisted spatial GPU dependency fixture and the renderer Mesh/cycle negative fixtures. Screen/resource ownership, graphics-free lifecycle, scheduler/research isolation and scoped cycle checks passed.

## Lake publication ownership

There is no specialized mutable lake workspace, so a new workspace publication static rule is not applicable. Lake stage values complete before `RegionalSnapshotLakes` assembly. The public snapshot facade keeps the cached result private, copies arrays and nested lake structures in `copyResult()`, and returns detached views from lake-specific accessors. Request-order tests exercise the retained public snapshots after later generation calls. The supporting source audit is in [lake publication ownership](lake-publication-ownership.md).

The command logs are preserved under `architecture-tests/`. `architectureCheck.log` and `rendererArchitectureCheck.log` exit 0. `android-compile.log` records a successful compile and an Android SDK XML version warning. `check.log` exits 1 only at `:core:detekt` with 272 findings; see [static analysis](static-analysis.md).
