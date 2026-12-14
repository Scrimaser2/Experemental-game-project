# Internal package API boundaries (ARCH-009)

## Measured state

| Item | Value |
|---|---|
| Core main files declaring `internal` members | 87 |
| `internal` declarations (class/object/function/value/interface) | 238 |
| Enforcement mechanism | Kotlin module visibility only |

Kotlin `internal` is module-wide: any class in `:core` can access these declarations regardless
of package. It therefore does **not** express a logical package API such as "regional stages may
use the partitioner entrypoint but not its mutable workspace".

## Actual ownership boundaries identified

| Subsystem | Intended public surface | Implementation stages / workspaces |
|---|---|---|
| Regional generation | `RegionalTerrainGenerator.generate` (internal entrypoint), `RegionalTerrainResult` | `regionalstage.*` preparation, routing, workspace classes |
| Partitioning | `ConservativeRegionPartitioner.partition`, `RegionalPartitionResult.contract` | `RegionalPartitionContractMaterializer` stages |
| Drainage | `RegionalDrainageResolver.resolve`, `RegionalDrainageResult` | `RegionalDrainageStages`, conditioning internals |
| Effective graph | `EffectiveHydrologyGraphBuilder`, `EffectiveHydrologyGraphV1` | topology preparation, flow propagation |
| Hydrology solver | `ConservativeHydrologyResolver` result | basin routing, cascade solver |
| Global hydrology | `com.dungeonMaster.generation` public model types | `GlobalHydrologyGraph` stages |

`RegionalRoutingWorkspace` is the clearest mutable workspace; the existing architecture gate
already proves that `RegionalRoutingResult` and `RegionalSnapshotAssembler` do not reference it.

## Status

ARCH-009 remains **NOT_ENFORCED**. There is no package API allowlist and no negative compilation
fixture proving that an external consumer cannot reach an implementation stage. Adding one would
require deciding the allowlist per subsystem (a real architecture decision), not just moving
classes behind interfaces. The measured `internal` counts are recorded here so a future change can
be compared against this baseline.
