# Internal package API boundaries - Phase 3B.4a.5.3

Gate: `:core:internalApiArchitectureCheck` (ARCH-009 scoped + ARCH-003/017/025 public
signature/platform leakage), unchanged task name and `core:check` wiring.

Derivation of protected internal families (post-A0): `tools/architecture/internal_inventory.py`
scans the five established roots recursively, derives each family package from the file's own
`package` declaration, recognizes internal type declarations in any modifier order
(annotated, multiline, nested - binary names with `$`), and cross-checks its type count
against an independent forward classification of every `internal` token (fail-closed).
Families at A0: geography 69, geography.regionalstage 88, generation 30, spatial 7,
runtime.streaming 8, runtime.terrain 1 (203 types; final counts in the H logs as the
refactoring added stage classes). The two 5.2 misses (`internal open class
LakeEquilibriumFailure`, nested `BoundaryGeometry`) are now derived and protected;
`ForbiddenOpenInternalFixture` proves the open-class case end-to-end from a compiled
external consumer.

Checker consumption: member references, declared descriptor/signature types, class-level
generic signatures, annotation/exception types, and CONSTANT_Class-only references
(class literals, casts, type tests, array components). Protected-target matching is exact,
top-level-owner, or descendant-of-listed; the previously dead `allowed_target_owners`
branch is implemented (no policy currently sets it). Published routing results/snapshot
assembly still must not reference `RegionalRoutingWorkspace` (forbidden-source rule), and
`RegionalTerrainGenerator` remains the only documented regionalstage entrypoint.

Limits (ARCH-009 stays PARTIAL as a full rule): protection is scoped to the declared Core
families; internal functions/properties are inventoried but not class-protected (they
compile to facades/mangled members - recorded limitation); adapter-module internals are
unclassified; dynamic/reflection access is out of static scope. Public classes are not
classified as internal by the derivation.
