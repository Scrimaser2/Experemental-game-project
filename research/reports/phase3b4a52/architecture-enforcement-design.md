# Architecture enforcement design (Phase 3B.4a.5.2)

Existing Gradle tasks remain the entrypoints; Gradle builds, resolves
inputs, selects scopes and fails the build. Analysis algorithms, policies,
fixture harnesses and structured reporting live in `tools/architecture/`
(no second, weaker implementation; no production classpath change; no new
bytecode library — the analyzers use only `jdeps` output and a self-contained
JVM classfile parser over the JDK/Python already in the toolchain).

## Shared analysis model

- `tools/architecture/package_graph.py` — exact/logical dependency graphs
  from `jdeps -verbose:class` plus an authoritative compiled-class inventory
  (fqcn, exact package, module, source set/variant, SHA-256 of the class
  file) and a positive coverage manifest (`--analyzed`) of the classes
  actually passed to `jdeps`. Tarjan SCC runs independently on the exact
  package graph and on the logical-layer graph; every reported cycle hop is
  backed by a real class edge, emitted as a representative. Explicit
  forbidden directions are reported separately from SCCs. Policy is
  validated before analysis (unknown nodes, conflicting overrides, missing
  scopes fail closed).
- `tools/architecture/bytecode_checks.py` — member-aware classfile checks
  used by deterministic-kernel (ARCH-015), internal-boundary (ARCH-009),
  public-signature (ARCH-003/017/025) and test-isolation (ARCH-012) tasks.
  It parses the constant pool (field/method/interface references), field and
  method descriptors, generic `Signature` attributes, superclass/interfaces
  and access flags. Declared member types are treated as references in
  addition to constant-pool references, because a field of a protected type
  creates no member reference unless accessed.
- `tools/architecture/module_resolution_check.py` — resolved-component and
  root-layout checks (ARCH-004/012/016/018/019/022) over a JSON document
  produced from actual Gradle resolution; isolated fixture builds produce
  the same document shape through the same Gradle API.

Every finding carries rule ID, scope/module/source-set where known,
originating class and member where meaningful, target symbol, reference
kind, and reason. Output is stable sorted JSON plus a human summary.

## Scopes and auto-discovery

Nothing is keyed to a permanent list of today's classes:

- Graph scopes are re-derived from compiled outputs per run; hash/provenance
  mismatch or coverage gaps fail closed.
- ARCH-009 internal families for geography/generation/spatial/streaming/
  runtime.terrain are re-derived from current `internal` declarations each
  run; new regionalstage classes are protected by packagePrefix policy.
- ARCH-012 forbidden identities are re-derived from actual test/research/
  headlessTest/(rendering,lwjgl3 test) outputs minus production-main names.
- ARCH-015 scans every class in the declared kernel packages; new classes
  are covered automatically, and `nanoTime`/mutable-global allowlists are
  owner declarations (a new class using them fails closed).

## Static limits (documented, not hidden)

Class-level and member-aware bytecode analysis cannot prove absence of
reflection-based access, dynamic class loading, native-code effects,
source-only inline behavior that leaves no bytecode trace, or
nondeterminism injected through a legitimately injected interface
implemented outside the analyzed scope. Kotlin `internal` is JVM-public, so
ARCH-009 is enforced as an architectural owner policy over bytecode
references, not as language visibility. Deep immutability of an allowlisted
`static final` table is supported by source inspection plus the absence of
mutation paths in the analyzed scope, as recorded per entry.
