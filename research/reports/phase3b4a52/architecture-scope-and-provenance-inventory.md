# Architecture scope and provenance inventory

## Modules, source sets, variants (actual, measured this revision)

| Scope | Compiled output origin | Classes | Role in graphs/checks |
|---|---|---:|---|
| `:core` main | `core/build/classes/kotlin/main` (+java/main empty) | 617 | Production; logical policy owner; deterministic-kernel scope (all 8 declared packages = all of main) |
| `:core` research | `core/build/classes/kotlin/research` | 140 | Verification/research execution only; canonical ARCH-017 production-boundary scan includes it as Core research production output; never a production dependency target |
| `:core` test | `core/build/classes/kotlin/test` | 67 | ARCH-012 forbidden inventory source |
| `:core` researchTest | `core/build/classes/kotlin/researchTest` | 11 | ARCH-012 forbidden inventory source |
| `:core` headlessTest | `core/build/classes/kotlin/headlessTest` | 1 | ARCH-012 source; ARCH-024 launcher (only intentionally added verification artifact) |
| `:rendering` main/test | `rendering/build/classes/kotlin/{main,test}` | 38 main | Production adapter; ARCH-012 production scan + test inventory |
| `:lwjgl3` main/test | `lwjgl3/build/classes/kotlin/{main,test}` | 49 main | Production desktop adapter; ARCH-012 production scan + test inventory |
| `:research` main | `research/build/classes/kotlin/main` | 8 | Isolated research execution scope; analyzed as consumer, never reachable from production |
| `:android` debug | `android/build/tmp/kotlin-classes/debug` | 1 | Android debug variant analyzed |
| `:android` release | `android/build/tmp/kotlin-classes/release` | 1 | Android release Kotlin classes analyzed when present (present this revision; `compileReleaseKotlin` also executed in final verification). Minified/packaged release artifacts were not qualified. |

Combined repository graph: 713 distinct binary classes (Android debug and
release contribute the same single launcher class, counted once in the
combined inventory with per-variant inventories analyzed separately).

## Classpath provenance

- Production compile/runtime configurations per module are resolved by
  Gradle and dumped to JSON for `module_resolution_check.py`
  (`raw/final/architecture/module-resolution/*-components.json`).
- `jdeps` classpaths are the respective modules' runtime classpaths; the
  Android scope uses an explicit classpath (SDK `android.jar`,
  gdx-backend-android `classes.jar` extracted from its AAR, gdx core jar,
  Core/Rendering output dirs, Kotlin stdlib) because the Android
  `debugCompileClasspath` file set contains intermediate directories that
  `jdeps` cannot scan.
- The headless runtime classpath contains only Core main + headlessTest +
  third-party libraries (no graphics/Android/research/test entries);
  launcher logs every entry (`raw/final/` headless log).

## Existing mechanisms inventory (before this subphase) and disposition

| Mechanism | Before | Disposition |
|---|---|---|
| `:core:logicalDependencyArchitectureCheck` | Exact-package SCC only; silent source-drop; suffix-discarding parser; package-level classification masking | Hardened (AUD-51-01..04); task name/entrypoint retained |
| `:core:spatialStreamingArchitectureCheck` | jdeps package-prefix scopes with compiled fixtures | Preserved unchanged; still mandatory |
| `:core:deterministicKernelArchitectureCheck` | `javap -p -c` `// Method` text scan; broad `nanoTime` exemption; limited prefix list | Replaced by member-aware classfile analyzer + policy; task name retained; all prior detections preserved and extended |
| `:core:headlessRuntimeQualification` | Entry classification by name/prefix; 2 negative controls | Content-based inspection + derived identities + 5 additional controls; pins preserved |
| `:lwjgl3:terrainRendererArchitectureCheck` | Renderer ownership jdeps gate | Preserved unchanged |
| Root `architectureCheck` | Inline ARCH-019/016/002/017/022 | Preserved; ARCH-017 scoped to production outputs; ARCH-022 delegated to shared layout tool; new tasks added to its dependency graph |
| (none) | ARCH-009/012 enforcement | New `:core:internalApiArchitectureCheck`, `:core:productionTestIsolationArchitectureCheck` |
| (none) | Repository-wide graphs, resolved-component tool | New `repositoryGraphArchitectureCheck`, `moduleResolutionArchitectureCheck` |

Known false-positive/negative notes recorded during Checkpoint A:
`jdeps` archive summary lines mimic class edges (now separated);
`kotlin.*` targets reported `not found` when the extraction classpath is
incomplete (now classified expected-external only for declared prefixes,
and unexpected externals fail); Kotlin `internal` classes are JVM-public
(ARCH-009 enforced as owner policy, not visibility).
