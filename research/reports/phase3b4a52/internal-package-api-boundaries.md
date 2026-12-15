# Internal package API boundaries (ARCH-009)

## Boundary derivation (from actual code, not invented APIs)

Kotlin `internal` is module visibility, and internal classes are JVM-public;
the enforced boundary is therefore an explicit owner policy over bytecode
references (declared member types included), evaluated by
`:core:internalApiArchitectureCheck` over all 617 Core-main classes.

| Protected family | Derivation (auto-discovered) | Owning scope (allowed sources) | External contract |
|---|---|---|---|
| Regional stage implementation (`geography.regionalstage.*`) | Package-prefix policy; newly compiled classes in the package are protected automatically | Package itself (stage collaborators + orchestrator) | `RegionalTerrainGenerator` entrypoint + published contracts in `geography` |
| Mutable `RegionalRoutingWorkspace` | Target class (incl. nested) | Regionalstage package, **except** forbidden publication sources `RegionalRoutingResult`, `RegionalSnapshotAssembler` | Published routing results/snapshots (existing forbidden-class-edge rule retained in graph policy; ARCH-009 rule added here) |
| Geography internal stages | 68 `internal` top-level declarations re-derived from `geography/*.kt` each run | `geography`, `geography.regionalstage`, `runtime.terrain` (actual compiled consumers: 732/37/2 references) | Public geography contracts (e.g. `EffectiveHydrologyGraphV1`) |
| Generation internal stages | 29 declarations | `generation`, `geography`, `runtime.terrain` (actual consumers incl. 40 geography references) | Public generation entrypoints (`WorldModelGenerator`, resolvers) |
| Spatial internal components | 7 declarations | `spatial` only | Public spatial contracts/config |
| Streaming internal components | 8 declarations | `runtime.streaming` only | Public streaming entrypoints |
| Runtime terrain internals | 1 declaration | `runtime.terrain` only | Provider entrypoint |

Public-signature leakage is checked for every class outside the owning
scope: a public member (descriptor or generic signature) exposing a
protected type is a violation. Intra-owner signatures (e.g. stage
constructors taking the workspace) are collaboration, not leakage.

## Dedicated restrictions preserved/strengthened

- Regional stage ↛ `RegionalTerrainGenerator`: graph policy + ARCH-009
  external-consumer fixture (the generator itself is the declared entrypoint).
- Published result/snapshot ↛ mutable workspace: graph `forbidden_class_edges`
  retained; ARCH-009 adds the same rule at member level plus a compiled
  publication-class fixture.
- No independent-validator→solver-workspace dependency is introduced by
  this subphase; geography internal families (which include validator
  stages) are now owner-scoped, so a validator outside geography consuming
  solver internals would be rejected. (Boundary preserved, not redesigned.)
- Effective-graph construction ↛ partition orchestration: unchanged
  ownership; generation/geography internal-family scoping now statically
  bounds who may consume those internals.

## Fixture evidence

Accepted: entrypoint consumer, regionalstage internal collaborator,
runtime.terrain geography-internal collaborator, public-contract consumer,
Kotlin internal collaborator. Rejected: external workspace consumer,
consumer of a newly compiled unlisted regionalstage class, nested leak,
signature leak, publication-class workspace fixture, geography-internal
external consumer, spatial-internal external consumer, Kotlin external
consumer of internal stage. Full inventory:
`architecture-negative-fixtures.md`; raw findings:
`raw/final/architecture/internal-api/`.

## Production correction

None required: no production class violates a boundary. No interface was
added, no class moved, no name changed.

## Remaining gap (why ARCH-009 stays PARTIAL at full-rule scope)

Rendering/lwjgl3/research-module internal surfaces are not classified by
this policy. The declared Core geography/runtime families are enforced and
auto-discovered; extending owner classification to adapter modules belongs
to their owning subphases. Documented in the qualification matrix.
