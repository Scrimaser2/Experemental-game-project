# Architecture baseline

## Dependency direction

```mermaid
graph TD
  core[Core: domain, geography, spatial, runtime]
  rendering[Rendering: screens, assets, CPU mesh adapter]
  desktop[lwjgl3: desktop composition root]
  android[android: Android composition root]
  research[Research: visual and asset tools]
  rendering --> core
  desktop --> rendering
  desktop --> core
  android --> rendering
  android --> core
  research --> rendering
  research --> core
```

`core/src/research` is a non-production CPU research source set. Normal core artifacts exclude it. `research` is allowed to depend on runtime and rendering for explicit diagnostics; production modules may not depend on research.

## Ownership

| State/resource | Owner | Access and shutdown |
|---|---|---|
| Canonical world context | `CachedRegionalTerrainProvider` | Immutable after construction; synchronized bounded region cache |
| Chunk lifecycle and queues | `ChunkStreamingManager` | Manager lock serializes lifecycle; bounded worker and queues; `close()` shuts down worker |
| Terrain surface identity | `GameplayTerrainSurface` | Immutable config and source revisions; shared by viewer mesh and terrain queries |
| Camera and input | Desktop viewer adapter | Render thread only |
| GPU assets | Rendering/application layer | Graphics thread creation/disposal |
| Research streams | Explicit research runner | Runner owns files and closes them; gameplay does not export artifacts |

## Architecture rule coverage

`architectureCheck` checks direct and resolved production project dependencies, core source and compiled framework isolation, and root layout. The rule-by-rule status and missing verification are in [rule-matrix.md](rule-matrix.md). The matrix intentionally distinguishes enforceable checks from tests, manual review, and checks not run.

The Kotlin Detekt plugin is part of each module's `check` lifecycle. Its thresholds and active rules are configured in `detekt.yml`. Existing findings are not automatically regenerated or waived; the current legacy findings are recorded separately in the phase report. Run `./gradlew check --no-parallel --max-workers=1` to execute architecture checks, static analysis, and module test tasks.
