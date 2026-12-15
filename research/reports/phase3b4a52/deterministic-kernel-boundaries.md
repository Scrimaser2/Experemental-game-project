# Deterministic kernel boundaries (ARCH-015)

## Declared scope

All 617 compiled Core-main classes in the declared kernel packages
(`generation`, `geography` incl. `regionalstage`, `terrain`, `spatial`,
`runtime.terrain`, `runtime.streaming`, `terrainresearch`) — i.e. every
Core-main deterministic computation — discovered from compiled outputs each
run (no permanent class list). Runtime scheduling code inside
`runtime.streaming`/`runtime.terrain` is covered for randomness/clock/env
inputs; its legitimate `nanoTime` budget/diagnostic uses are declared
instrumentation owners (below). Research/test/headless source sets and
rendering mesh builders are outside the declared kernel scope (recorded
limitation for the full rule).

## Prohibited input families (member-aware classfile policy)

`tools/architecture/deterministic-policy.json`, evaluated by
`bytecode_checks.py` over constant-pool references (fields, constructors,
methods, interface methods):

- `Math.random`; unseeded `java.util.Random()` / `SplittableRandom()`
  (seeded `(J)` constructors accepted); `ThreadLocalRandom` (any);
  `UUID.randomUUID`; `SecureRandom` (any); `RandomGeneratorFactory` (any).
- Kotlin default randomness: field `kotlin.random.Random.Default`,
  any `kotlin.random.Random$Default` method, and implicit-source
  `CollectionsKt.shuffled/random` one-argument forms (verified against
  compiled Kotlin bytecode shapes). Explicit `Random(seed)` and
  `shuffled(Random(seed))` accepted.
- Wall clock: `System.currentTimeMillis`, `Instant.now`, `LocalDate/Time/
  DateTime.now`, `Zoned/OffsetDateTime.now`, `Clock.system*`.
- Ambient input: `System.getenv`, `System.getProperty/getProperties`,
  `TimeZone.getDefault`, `Locale.getDefault`.
- Unseeded `Collections.shuffle(List)`.
- `System.nanoTime` outside declared instrumentation owners.
- Mutable globals (see `mutable-global-and-instrumentation-policy.md`).

Seed provenance: a seeded generator whose seed originates from a forbidden
source is rejected at the seed-source reference (the call site cannot hide
the clock/env/random read that produced the seed value in analyzed scope).

## Production result

617 classes clean. The previous `javap` scan's detections are all preserved
and extended (Kotlin forms, env/properties, SecureRandom, shuffle,
mutable globals, `nanoTime` boundary). One production violation was found
and corrected (see below).

## Fixtures (originating class + member asserted in diagnostics)

| Scenario | Expected | Result |
|---|---|---|
| Explicit seeded Java/Kotlin random | ACCEPT | PASS |
| Injected immutable config + seed; instance workspace | ACCEPT | PASS |
| Java clock/random/UUID (pre-existing negatives) | REJECT | PASS |
| Kotlin default random + implicit shuffled/random | REJECT | PASS |
| Seed from env/clock (env/clock references in fixture) | REJECT | PASS (env/clock families) |
| Direct env/system-property from kernel | REJECT | PASS |
| nanoTime altering a branch / undeclared nanoTime class | REJECT | PASS |
| Declared measurement-only owner | ACCEPT (under declaring policy) | PASS |
| Timing supplied by undeclared helper class | REJECT | PASS (`UndeclaredNanoFixture`) |
| Static mutable scalar; static-final mutable list/array | REJECT | PASS |
| Immutable constants (`static final int/String`) | ACCEPT | PASS |
| Nested/companion paths | covered by classfile scan of all nested classes | PASS |

Raw findings: `raw/final/architecture/deterministic-kernel/`.

## Production correction (only production change in this subphase)

`TerrainResolutionProfile.PROFILES` was a public `val` holding a mutable
`LinkedHashMap` in a companion object (static-final mutable global).
It is now `Collections.unmodifiableMap(...)` built once at initialization.
Reads are unchanged; the 432-test suite and both differentials reproduce
exactly. The class remains in the documented mutable-global allowlist
because its descriptor type is still `java.util.Map` (now provably
unmodifiable at runtime); see the policy doc.
