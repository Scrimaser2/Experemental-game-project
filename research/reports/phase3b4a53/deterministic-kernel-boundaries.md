# Deterministic kernel boundaries - Phase 3B.4a.5.3

Gate: `:core:deterministicKernelArchitectureCheck` (ARCH-015 scoped), unchanged task name and
wiring (`core:check` depends on it). Scope: all compiled Core-main classes under the seven
declared kernel package prefixes (generation, geography incl. regionalstage, terrain,
spatial, runtime.terrain, runtime.streaming, terrainresearch). A0 added a fail-closed
completeness assert: any compiled Core-main class outside those prefixes fails the gate
until an explicit scope decision is recorded, so a new numerical package cannot escape.

Evidence at the final revision (Checkpoint H logs in `raw/final/`):

- Production scan passes (708 compiled kernel classes at Checkpoint G; final count in H logs).
- Forbidden-input detection is member- and method-aware: unseeded `Random`/`SplittableRandom`
  constructors, `Math.random`, `ThreadLocalRandom`, `SecureRandom`, `UUID.randomUUID`,
  `RandomGeneratorFactory`, Kotlin default-random surfaces, unseeded shuffle paths, wall
  clocks (`currentTimeMillis`, `java.time.*.now`, default clocks/zones/locales), environment
  and system properties - each attributed to its originating method in the diagnostic.
- nanoTime: only the 18 declared method sites pass (see mutable-global policy doc);
  undeclared class and undeclared-method fixtures are rejected.
- Mutable globals: inverted static-final reference rejection with exact field records
  (see mutable-global policy doc); second-field/nested/custom-holder fixture rejected.
- Seeded/injected controls accepted (seeded Random/SplittableRandom/shuffle, instance
  workspaces, primitive/String/own-type static fields).

Scoped limits (ARCH-015 stays PARTIAL): no data-flow taint proof (a declared site could in
principle branch on elapsed time - excluded by inspection of all 18 sites, not by the
analyzer); hierarchy/subclass resolution for forbidden owners is not performed (a production
subclass of a forbidden JDK type would be scanned under its own name - no such class exists
in Core main today, verified by the production scan inventory); reflection/dynamic code and
rendering deterministic builders are out of the declared scope.
