# Production / test-helper isolation (ARCH-012)

## Provenance inventory

Forbidden identities are derived each run from actual compiled outputs of
`:core` test (67 classes), researchTest (11), headlessTest (1), plus
rendering and lwjgl3 test outputs — **minus** any binary name also present
in production main. 123 test/verification-only identities this revision.
Ownership is by compiled-output origin, never by package name: e.g.
`com.dungeonMaster.terrainresearch.RegionalRiverMetrics` is legitimate
production main code (historical package name) and remains allowed, while
same-package research runners in the `research` source set are forbidden
in production. Binary-name collisions across source sets would be excluded
from the forbidden set only when the identical name exists in main
(0 such collisions this revision).

## Enforcement (three mechanisms, one rule)

1. **Compiled references** — `:core:productionTestIsolationArchitectureCheck`
   scans 713 production classes (Core/Rendering/Lwjgl3/Research mains +
   Android debug) with the shared classfile analyzer against the derived
   forbidden inventory, including declared member types. Result: 0 violations.
2. **Resolved classpaths** — `moduleResolutionArchitectureCheck` dumps each
   module's actual resolved production components (compile/runtime incl.
   Android variants) and rejects test-only groups (`org.junit.*`,
   `org.opentest4j`, `org.apiguardian`) via `module_resolution_check.py`.
3. **Packaged artifacts** — a forbidden reference packaged into a
   neutrally named JAR is detected from its actual class entries after
   extraction (fixture); the headless gate applies the same content
   principle to its runtime classpath (AUD-51-05).

The research module's own execution scope is legitimate: it depends on
Core/Rendering mains (declared direction) and is scanned as production for
test-helper references, but Core *research source-set* output remains
research infrastructure (ARCH-004/018/023), not a test helper.

## Fixtures

- Production-like consumer referencing real `ChunkStreamingTest`: rejected.
- Same class bytes with the test classpath absent (missing test-only
  symbol): rejected by identity with correct source/target.
- Helper class inside neutrally named `neutral-library.jar`: rejected.
- Production-contract consumer and historically-named production consumer:
  accepted.
- Isolated Gradle fixture with transitive JUnit via a helper project:
  resolved graph rejected by the shared resolution tool.

No forbidden dependency was added to the active production build; all
negative classpath evidence comes from isolated fixture builds.
