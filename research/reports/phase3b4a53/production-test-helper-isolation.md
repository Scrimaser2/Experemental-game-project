# Production/test helper isolation - Phase 3B.4a.5.3

Gate: `:core:productionTestIsolationArchitectureCheck` (ARCH-012), unchanged task name and
`core:check` wiring; the fictitious `--policy '{}'` invocation is gone (explicit
policy-free test-isolation mode with a required nonempty forbidden inventory).

Provenance model (post-A0): every compiled class in every scope contributes an entry
`(fqcn, scope, path, sha256)` written to `binary-identity-provenance.tsv` in the task
report directory. Test scopes inventoried: core test/researchTest/headlessTest,
rendering test, lwjgl3 test (123 forbidden identities at A0). `research:test` and Android
tests are recorded discovered absences (no sources), never invented scopes.

Production scopes scanned separately, each required to exist and be nonempty:
core:main, core:research, rendering:main, lwjgl3:main, research:main, android:debug,
android:release (854 classes at A0). Absent sibling java/kotlin output directories are
logged per scope, but a scope with no present root or no classes fails closed.

Collisions: duplicate FQCN with conflicting hashes inside one scope fails; any FQCN present
in both a test scope and a production scope fails with full provenance (no silent
subtraction - the 5.2 set-minus behaviour is removed). Android debug/release are mutually
exclusive variants scanned as separate scopes and are not collisions. Zero collisions at
this revision (asserted by the gate).

References consumed: member references, declared types, and class-only references
(controls: field-type fixture, class-literal/`instanceof` fixture, neutral-archive fixture).
Historically named production package `terrainresearch` in Core main remains allowed by
provenance (positive control fixture unchanged). Packaged/minified Android artifacts and
dynamic code generation are explicitly unqualified (only the compiled Kotlin variant
outputs are examined).
