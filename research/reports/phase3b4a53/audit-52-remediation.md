# AUD-52 remediation - Phase 3B.4a.5.3 Checkpoint A0

Note on numbering: the repository contains no AUD-52 document at `b16fdeb` (the 5.2 audit is
external). Items below use the numbering of the task prompt (Section 7), mapped to the concrete
mechanisms verified in code during exploration; each item stands on its own evidence.

## AUD-52-01 - field-specific global ownership - RESOLVED (scoped)

* Before: `mutable_global_allowlist` held five owner classes; any static-final mutable-typed
  field in those classes (and, via top-level `$`-widening, in nested classes) was exempt.
* After: `tools/architecture/deterministic-policy.json` carries exact
  `(owner, field, descriptor, purpose, ownership)` records for the five fields
  (`HydrologyResolver.neighbors`, `ConstrainedRegionalRouter.dirs`,
  `ChunkDependencyResolver.regionOrder`, `RuntimeSessionId.next`,
  `TerrainResolutionProfile.PROFILES` - bytecode owners/descriptors verified with `javap`:
  three are companion-hoisted static fields of the outer class).
  The checker now *inverts* the rule: every static-final reference field is rejected unless it
  is an exact allowlist record or a principled carve-out (primitive, `String`, own-type
  singleton/enum constants, own `$Companion`). A fresh inventory of all 617 Core-main classes
  confirmed exactly those five fields exist outside the carve-outs, so inversion is complete
  today and rejects new mutable fields in approved classes, nested classes, and custom holders
  (e.g. `StringBuilder`) by construction.
* Stale/duplicate/malformed records: duplicates and missing fields fail schema validation;
  stale records fail a complete-scope scan passed with `--require-allowlist-consumed`
  (production kernel scope only; fixture scans remain scope-relative).
* Controls: Gradle fixture `allowlisted-owner-second-field-rejected` (exact `next` record passes;
  second `List` field, `StringBuilder` field and nested-class `int[]` field are rejected);
  new Python unit tests `MutableGlobalTest` (5 tests).
* Direct immutability regression: `GameplayTerrainSurfaceTest` gained
  `published resolution profiles reject external mutation` - put/remove/clear through a mutable
  view throw `UnsupportedOperationException`, keys/default/profile values unchanged, repeated
  twice in-process. No production mutation is performed by the test.

## AUD-52-02 - time instrumentation cannot become numerical input - RESOLVED (scoped)

* Before: `nano_time_allowed_classes` exempted `System.nanoTime` class-wide (plus nested-class
  widening); constant-pool evidence carried no originating method.
* After: `bytecode_checks.py` parses method `Code` attributes with a full instruction walker
  (JVMS operand lengths, `wide`, switches, `invokeinterface`/`invokedynamic` operands) and
  resolves member/class/handle/bootstrap references per originating method. The production
  policy declares 18 exact method sites (owner + method name + descriptor) - 13 pre-existing
  sites inventoried from compiled bytecode (including `ChunkStreamingManager` nested classes
  previously covered only by top-level widening) and 5 new generator-stage sites plus the
  `searchBudgetExhausted`-adjacent site after Checkpoint G (`RegionalTerrainGenerator`'s old
  mangled `generate$core` site was removed when its body moved to stages).
* Rejected: nanoTime in an undeclared class, in an undeclared method of a declared owner class
  (Gradle fixture `undeclared-nano-method-rejected` + Python `NanoTimeSiteTest`), and
  unattributed constant-pool references report `<unattributed-constant-pool>` as origin.
* Boundary of the claim (explicit): a method allowlist proves *where* clock reads occur, not
  data flow. No taint proof is claimed; timing-derived branching inside a declared site is
  excluded by code inspection of the declared sites (all are `metrics?.let`/guarded elapsed-time
  records) and by the differential fingerprints. ARCH-015 therefore stays PARTIAL with
  strengthened scoped evidence. Runtime scheduling budgets (`ChunkStreamingManager`,
  `CachedRegionalTerrainProvider`) are declared sites of the same list, distinguished by owner.
* Measurement attribution preserved: checkpoint calls and their order were moved verbatim with
  the stage bodies in Checkpoint G; the `HydrologyResolver.resolve` site keeps its original
  null-guarded pattern (`0L` without a clock read when timings are absent).

## AUD-52-03 - non-member class references - RESOLVED (scoped)

* After: the parser emits a class-reference inventory (every `CONSTANT_Class` entry normalized
  for arrays, annotation types, exception types, Code-attribute class instructions and
  bootstrap MethodType/handle arguments). Internal-boundary, test-isolation and
  public-signature checks consume it alongside member references and declared types
  (including class-level generic signatures and annotations).
* Controls: Gradle fixtures `ForbiddenClassLiteralFixture` (class literal / `instanceof` / cast /
  array creation against `RegionalRoutingWorkspace` with no member invocation),
  `ForbiddenClassLiteralHelperFixture` (ARCH-012), Python `ClassReferenceTest` (4 shapes),
  and `ForbiddenOpenInternalFixture` for newly-derived types.
* Explicit limits: reflection/MethodHandle dynamic lookup strings, invokedynamic bootstrap
  *string* arguments and runtime-generated classes are not resolved; annotation element
  *values* that are class constants are covered via CONSTANT_Class entries. No substring
  matching on string constants is used.

## AUD-52-04 - source-derived internal declarations - RESOLVED (scoped)

* Before: a line-anchored Groovy regex over direct-child `*.kt` files; verified misses at
  `b16fdeb`: `internal open class LakeEquilibriumFailure` and nested
  `internal data class BoundaryGeometry`.
* After: `tools/architecture/internal_inventory.py` (token/brace parser over comment- and
  literal-stripped sources, annotations dropped, packages read from `package` declarations,
  nested types recorded as binary names). An independent forward scan classifies every
  `internal` token and cross-checks the internal *type* count; mismatch fails closed.
  Derived counts on the five roots: generation 30 (was 29), geography 69 (was 68),
  geography.regionalstage 88 (newly derived; previously covered only by the prefix rule),
  spatial 7, runtime.streaming 8, runtime.terrain 1.
* The Groovy regex block was deleted from `core/build.gradle`; the task invokes the Python
  tool and fails on error. Bounded limitations are recorded in the tool output: internal
  functions/properties/constructors are inventoried (27 funs now classified) but not
  class-protected; string-template contents are blanked; generated code is out of scope.
* Controls: `test_internal_inventory.py` (10 tests: reordered modifiers, annotated/multiline,
  nested binary names, comments/strings, member classification, `internal open class` shape)
  plus the compiled `ForbiddenOpenInternalFixture` end-to-end (generation-external spatial
  consumer of the formerly-missed `LakeEquilibriumFailure` is now detected).

## AUD-52-05/06 - ARCH-012 variants and wiring - RESOLVED (scoped)

* Task dependencies now include `:rendering:testClasses`, `:lwjgl3:testClasses`,
  `:research:testClasses`, `:android:compileReleaseKotlin` (plus debug).
* Inventories are provenance-aware (`fqcn, scope, path, SHA-256`), required scopes fail closed
  when all output roots are missing or produce no classes; absent sibling (java/kotlin)
  directories are logged per scope. Production scopes scanned separately: `core:main` (617),
  `core:research` (140), `rendering:main` (38), `lwjgl3:main` (49), `research:main` (8),
  `android:debug` (1), `android:release` (1) = 854 classes against 123 test-only identities
  from 5 test scopes. Android has no test source set (discovered absence, logged);
  `research:test` has no sources (discovered absence, logged, scope not invented).
* The fictitious `--policy '{}'` invocation was removed; test-isolation is an explicit
  policy-free mode requiring a nonempty `--forbidden-targets` inventory (see AUD-52-08).

## AUD-52-07 - duplicate binary identities - RESOLVED (scoped)

* `bytecode_checks.scan_classes` reports `duplicate-binary-identity` when two class files share
  an FQCN with different content hashes (identical duplicates from overlapping roots dedupe).
* ARCH-012: duplicates within one scope with conflicting hashes fail; test-vs-production
  collisions fail with full provenance (no silent set subtraction). Zero collisions at this
  revision (asserted by the gate).
* Repository graph (root `build.gradle`): `.unique { fqcn }` replaced by `dedupeChecked`
  (conflicting module/hash provenance throws with paths+hashes). Android debug/release are
  separate scopes; the combined union explicitly uses `android:debug` as its representative
  and logs the exclusion of `android-release` (their bytes differ - verified by SHA-256).
  Combined graph remains 713 classes / 12 packages / 30 edges / 0 SCCs.
* Controls: Python `ScanIdentityTest` (conflicting duplicate reported, identical deduped);
  the pre-existing `duplicate-inventory` python-inventory fixture still passes.

## AUD-52-08 - fail closed on invalid/missing policies - RESOLVED

* Missing/unreadable/malformed policy files, non-object roots, unknown keys, empty required
  lists, malformed entries and duplicate records all produce `invalid-policy` violations and
  exit 1 before scanning (schema validation per check in `validate_policy`).
* `--check` unknown values fail via argparse choices; test-isolation requires
  `--forbidden-targets` present and nonempty and rejects `--policy`;
  `--require-allowlist-consumed` is rejected for non-deterministic checks.
* Malformed class files still fail closed as `malformed-classfile`; empty scopes fail as before.
* Controls: Python `CliFailClosedTest` (7 tests) plus every pre-existing Gradle fixture now
  running under the validated schemas (deterministic fixture policy updated to method sites).

## AUD-52-09 - verification-infrastructure maintainability - ADDRESSED (bounded)

* Moved out of `core/build.gradle`: the internal-declaration derivation (now
  `tools/architecture/internal_inventory.py`, unit-tested) and the provenance inventory logic
  was rewritten in place with named closures. `bytecode_checks.py` gained the Code walker,
  class-reference inventory and schema validation; it is covered by 19 new unit tests
  (`test_bytecode_checks.py`) instead of only Groovy fixtures.
* No task names, inputs/outputs or policy semantics were changed beyond the corrections above;
  local/offline execution is preserved (`python3` invocations as before).
* `core/build.gradle` length grew where fixtures were added (new AUD controls); the moved
  parser (~250 lines) is the offsetting maintainability improvement. Exact before/after line
  counts are recorded in `source-metrics.md`.

## AUD-52-10 - fixture count reconciliation - RESOLVED for this subphase

* Historical 5.2 reports were not rewritten. This subphase recounts from raw logs with an
  explicit rule: distinct `fixture <label>: OK`-style labels per final architecture log,
  excluding duplicated runs across logs. At A0 the recount found 52 distinct labels in
  `architectureCheck` output (50 at 5.2 + `undeclared-nano-method-rejected` +
  `allowlisted-owner-second-field-rejected` + `class-literal-test-helper-reference-detected`
  − production-scan relabeling changes), with the logical-dependency family at 22 scenarios
  (not 20 as the old prose claimed). The final inventory is in `architecture-negative-fixtures.md`.
* Analyzer Python unit tests are counted separately from compiled fixtures and from JUnit
  functional tests (59 = 30 pre-existing + 29 new).

Scoped rule effects (no full-rule promotion beyond evidence): ARCH-009 scoped evidence widened
(derived inventory incl. regionalstage + class references); ARCH-012 re-earned only with the
clean standalone proof required by the prompt (see clean-standalone-gate-verification.md);
ARCH-015 scoped evidence strengthened (method sites, field inversion) but remains PARTIAL
(no data-flow taint proof, rendering/dynamic inputs out of scope). ARCH-001/003 scoped passes
and all other statuses are unchanged; see `architecture-qualification-matrix.md`.
