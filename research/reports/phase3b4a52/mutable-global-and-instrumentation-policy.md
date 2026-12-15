# Mutable-global and instrumentation policy (ARCH-015)

## Mutable global state

Enforced over compiled kernel classes:

- Any non-final, non-synthetic `static` field declaration is rejected
  (`mutable-static-field`). Production this revision: none.
- Any `static final` field whose descriptor is an array or a
  `java.util.*` type is rejected unless its owning class is in the
  documented allowlist below. A `static final` reference does not prove
  deep immutability, so allowlist entries carry source-verified ownership
  justification; a new unclassified mutable global fails closed.
- Instance-owned mutable state (per-world/per-operation workspaces,
  per-runtime caches owned by an explicit component) is accepted — it is
  not process-global ambient state. Compiler-generated synthetics are
  excluded. Kotlin `object` singletons are instance state of that object;
  their mutable fields are instance fields, not statics, and ownership is
  the object's declared responsibility.

Allowlist (complete production inventory of static-final mutable-typed
fields this revision — exactly 5 fields):

| Owner.field | Type | Justification (source-verified) |
|---|---|---|
| `HydrologyResolver.neighbors` | `Neighbor[]` | `private val` immutable 8-neighbor lookup inside an internal object; iterated read-only, never element-written |
| `ConstrainedRegionalRouter.dirs` | `Pair[]` | `private val` direction lookup, read-only iteration |
| `ChunkDependencyResolver.regionOrder` | `Comparator` | `private companion val`, stateless `compareBy` comparator |
| `RuntimeSessionId$Companion.next` | `AtomicLong` | Documented process-local runtime identity allocator ("never participates in persistent content hashes"); allocates session/request identities only — verified no numerical kernel consumes it as a computation input |
| `TerrainResolutionProfile$Companion.PROFILES` | `Map` | Prepared once; after this subphase wrapped in `Collections.unmodifiableMap` (public surface cannot mutate it). Reads via `getValue` unchanged |

Scanning for `PUTSTATIC` alone would not prove absence of mutation through
a shared reference; hence the policy combines declaration-shape rejection
with the explicit, finite allowlist above and behavioral evidence
(differential corpora are invariant across runs/cache modes).

## Time instrumentation is not a numerical input

`System.nanoTime` is permitted only in declared instrumentation-owner
classes (`nano_time_allowed_classes` in `deterministic-policy.json`),
identified from actual measurement sites:

- Metrics-gated kernels: `HydrologyResolver` (diagnostic timings map,
  populated only when a timings collector is supplied),
  `RegionalTerrainGenerator`, `RegionalLakeGeometryPreparation`,
  `RegionalLakeShorelineConstruction` (elapsed values passed only to
  `metrics?.record(...)`), `ConservativeRegionPartitioner` (elapsed stored
  in a diagnostic result field, not read by any numerical decision).
- Runtime scheduling owners: `ChunkStreamingManager` (completion budget —
  scheduling only, never terrain/hydrology values),
  `ChunkCandidateSelector` (queue timestamp), `CachedRegionalTerrainProvider`
  (stage diagnostic fields).

The boundary is structural (owner class), not comment-based: the identical
`nanoTime` call in any other kernel class — including a helper that would
supply timing to a kernel — is rejected (fixture-verified). Elapsed-time
values in diagnostic fields are preserved exactly as before; verification
that they do not feed numerical decisions rests on the unchanged
differential corpora plus the structural separation (metrics collectors
receive values through the declared record/timings sinks only).

## Limits

Reflection, dynamic proxies, native code, and nondeterminism injected via
externally implemented injected interfaces are outside static reach; the
composition boundary for deterministic implementations is the existing
Core construction code, whose outputs are pinned by the differential
corpora. No new clock abstraction was introduced into hot loops.
