# Mutable-global and instrumentation policy - Phase 3B.4a.5.3 (post-A0)

## Mutable globals (ARCH-015, core-kernel scope)

Policy file: `tools/architecture/deterministic-policy.json`, section `mutable_globals`.
Rule: a static-final *reference* field in a kernel class is rejected unless it is (a) an exact
field-level allowlist record `(owner, field, descriptor)` with purpose/ownership, or (b) a
principled carve-out: primitive descriptor, `java/lang/String`, the class's own type
(singleton/enum constants), or the class's own `$Companion` instance. Non-final static fields
(synthetic excepted) are rejected regardless of type. Array fields and `java.util.*` fields
have no blanket exemption.

Exact allowlist records (the complete inventory outside carve-outs over all compiled
Core-main classes, verified mechanically):

| Owner | Field | Descriptor | Purpose / ownership |
|---|---|---|---|
| `generation.HydrologyResolver` | `neighbors` | `[Lcom/dungeonMaster/generation/HydrologyNeighbor;` | Fixed D8 offsets in traversal order; private lookup populated at class init, never mutated. (Element type renamed `Neighbor`->`HydrologyNeighbor` in Checkpoint B; record updated in the same commit.) |
| `geography.ConstrainedRegionalRouter` | `dirs` | `[Lkotlin/Pair;` | Fixed 8-direction search order; private, never mutated. |
| `spatial.ChunkDependencyResolver` | `regionOrder` | `Ljava/util/Comparator;` | Deterministic RegionId ordering; stateless comparator created once (companion-hoisted field). |
| `spatial.RuntimeSessionId` | `next` | `Ljava/util/concurrent/atomic/AtomicLong;` | Process-unique runtime session identity (not a numerical input); only `create()` increments (companion-hoisted field). |
| `terrain.TerrainResolutionProfile` | `PROFILES` | `Ljava/util/Map;` | Published resolution profiles; `Collections.unmodifiableMap` created once; external mutation rejected (direct regression test in `GameplayTerrainSurfaceTest`). |

Stale records fail a complete-scope scan (`--require-allowlist-consumed`, production kernel
scope in Gradle); duplicate/malformed records fail schema validation before scanning.
Limits: finite static checks do not prove arbitrary object-graph immutability or aliasing;
own-type singleton fields are the documented carve-out.

## Time instrumentation (ARCH-015, core-kernel scope)

`System.nanoTime` is permitted only at declared method sites
(`nano_time_allowed_sites`: owner FQCN + method name + descriptor, 18 records at final).
Attribution comes from decoding each method's `Code` attribute; bootstrap/indirect references
are attributed through their invokedynamic/dynamic instruction. Numerical-kernel sites are
the guarded elapsed-time records in HydrologyResolver, ConservativeRegionPartitioner and the
regionalstage stages; runtime scheduling sites (streaming/terrain providers) are declared
separately in the same list and are not numerical kernels. Wall-clock values never feed
physical inputs, seeds, identities, tie-breaking or termination in the declared sites
(verified by inspection of every declared site plus the exact differential fingerprints);
this is a scoped static claim, not a data-flow taint proof - ARCH-015 remains PARTIAL.
