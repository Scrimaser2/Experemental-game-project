# Architecture negative fixtures - Phase 3B.4a.5.3

Counting rule (AUD-52-10 reconciliation): distinct fixture labels in one final
`architectureCheck` log (`fixture <label>: OK` / `ARCH-015 fixture <label>: OK` /
`ARCH-012 fixture <label>: OK` forms, deduplicated within the log; production-scan expects
are marked separately from compiled fixtures). Python analyzer unit tests and JUnit
functional tests are counted in their own categories and never added to fixture counts.

Inventory by family (labels verified against the A0 final log; final H log recount is in
`raw/final/`):

- Deterministic kernel (ARCH-015): production-kernel-scope (scan), forbidden-java-detected,
  allowed-java-accepted, declared-instrumentation-accepted, undeclared-nano-rejected,
  **undeclared-nano-method-rejected** (new), **allowlisted-owner-second-field-rejected** (new),
  forbidden-kotlin-detected, allowed-kotlin-accepted = 9 labels (8 fixtures + 1 scan).
  The 13-row 5.2 deterministic table is restated honestly: most rows are sub-assertions
  (`requiredSubstrings`) of the single `forbidden-java` compiled fixture, not 13 fixtures.
- Internal boundaries (ARCH-009/003/017/025): production-internal-boundaries,
  production-signatures, production-platform-isolation (scans) + internal-boundary-forbidden-detected
  (incl. **ForbiddenClassLiteralFixture** and **ForbiddenOpenInternalFixture**, new),
  AllowedEntrypointFixture-accepted, AllowedInternalCollaboratorFixture-accepted,
  AllowedGeographyInternalCollaboratorFixture-accepted, AllowedPublicContractFixture-accepted,
  kotlin-internal-forbidden-detected, kotlin-internal-collaborator-accepted,
  graphics-signatures-detected, domain-signature-accepted,
  desktop-and-streaming-platform-leaks-detected, reusable-runtime-control-accepted,
  android-platform-leak-detected, android-signature-leak-detected = 16 labels.
- Logical dependency (ARCH-010 scoped): 22 compiled/raw scenario labels (acyclic, diamond,
  two-cycle, three-cycle, cycle-with-tails, same-package, nested-class, multiple-sccs,
  lower-contract, coverage-ghost, unresolved-internal/external/expected-external,
  mixed-unclassified, duplicate-inventory, empty-scope, logical-acyclic,
  logical-same-package-cycle, logical-three-cycle, production-generation-forbidden,
  production-geography-forbidden, production-unlisted-package). The 5.2 prose count of 20
  was wrong; the log enumeration is 22. Historical 5.2 artifacts are preserved unchanged;
  the correction applies to this subphase's reporting only.
- ARCH-012: production-no-test-helpers-<scope> (7 scans), production-like-test-helper-reference-detected,
  **class-literal-test-helper-reference-detected** (new), missing-test-symbol-detected,
  production-contract-and-historical-name-accepted, neutral-archive-test-helper-detected.
- Module resolution: 6 fixture labels + 5 production module graphs (unchanged).
- Spatial streaming gates: 6 negative-fixture lines (unchanged).
- Headless (ARCH-024): 7 controls (unchanged set).
- Python analyzer unit tests: 59 (25 package-graph + 5 module-resolution pre-existing,
  + 19 bytecode_checks + 10 internal_inventory new) - unit tests, not fixtures.

Every fixture above is executed by the real Gradle gates in Checkpoint H against the final
policy files; a fixture whose diagnostic kind/target does not match fails the build.
