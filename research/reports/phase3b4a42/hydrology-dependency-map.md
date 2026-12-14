# Hydrology dependency map

## Source-derived flow

```text
GeneratedWorld / legacy Hydrology
  ├─> ConservativeHydrologyResolver (facade)
  │     ├─> basin routing preparation
  │     ├─> basin physical terms + terrestrial runoff
  │     └─> basin cascade + conservative lake solver
  │           └─> ConservativeHydrologyResultV1
  ├─> effective topology (conservative or legacy policy)
  │     └─> policy-specific flow propagation
  │           └─> conservative spatial path reconstruction
  │                 └─> EffectiveHydrologyGraphV1
  └─> physical inventory / independent world validation

EffectiveHydrologyGraphV1 + physical inventory
  └─> region ownership
        ├─> physical transfer reconstruction + canonical crossings
        ├─> logical lake accounting allocation
        └─> ledger + partition identity
              └─> contract materialization
                    └─> RegionalTerrainGenerator
                          ├─> existing route/lake coordinators
                          ├─> drainage topology, conditioning, accumulation
                          ├─> generic flow evidence and lake cascade adjustments
                          └─> qualification + RegionalSnapshotAssembler
```

## Dependency directions verified from source

- Global generation hydrology owns conservative basin preparation and equilibrium orchestration. Its architecture scope rejects geography, rendering, desktop, Android and research dependencies.
- Effective graph preparation consumes generated-world and conservative hydrology records. Flow propagation names conservative and legacy policy explicitly. The independent validator consumes only graph/world evidence and audit contracts.
- Regional partitioning consumes the effective graph and authoritative physical inventory. It no longer calls `RegionalTerrainGenerator` to compute graph identity; both the contract materializer and generator use `EffectiveHydrologyGraphIdentity`.
- Regional contracts are built from partition/graph/inventory inputs. They do not depend on regional terrain generation.
- Regional drainage computation does not depend on snapshot assembly. The generator passes explicit terrain, runoff, import and constraint state into `RegionalDrainageResolver.resolve`.
- `RegionalTerrainGenerator` owns orchestration order and invokes specialized stages. `RegionalSnapshotAssembler` owns final regional snapshot construction.
- Research characterization consumes production contracts from the research source set; production hydrology code does not depend on research exporters.

## Enforcement

The compiled class scopes are `globalHydrology`, `geography`, and `regionalGeneration`, alongside the existing spatial, streaming, provider and canonical-terrain scopes. The `architectureCheck` report records class counts, rules and fixture results. The global hydrology fixture deliberately compiles a forbidden dependency on `EffectiveHydrologyGraphV1`; the geography fixture compiles a forbidden research-exporter dependency. Existing negative fixtures remain unchanged and are rerun in the final gate.

Package placement alone is not used as the dependency proof: the build checks compiled classes with `jdeps` and requires each scope to be nonempty.
