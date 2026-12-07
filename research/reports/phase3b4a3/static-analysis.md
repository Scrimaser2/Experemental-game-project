# Static analysis and architecture verification

## Detekt

Detekt configuration, thresholds and suppressions were not changed. The final `:core:detektMain` invocation failed with **132 findings** across core main and research. Parsing its generated Checkstyle report found **zero findings** in the scoped spatial, materialization, streaming, and regional provider components, including newly extracted components. This meets the scoped zero-finding target while repository checks remain blocked by existing geography and research debt.

The final aggregate `./gradlew check --no-parallel --max-workers=1` failed at `:core:detekt` with **278 issues**. It is not reported as passing. The SDK emitted a compatibility warning because installed command-line tooling understands SDK XML only through v3 while the local SDK contains v4 metadata; Android compilation nevertheless passed in the full module verification run.

## Architecture gates

- `architectureCheck`: PASS. Auto-discovered 74 spatial, 36 streaming, 2 regional provider and 21 canonical terrain production JVM classes. It scanned 73 core source files and 589 compiled classes, enforced dependency direction and framework isolation, and detected an unlisted forbidden GPU dependency fixture.
- `:lwjgl3:terrainRendererArchitectureCheck`: PASS. Screen/resource ownership, graphics-free lifecycle, scheduler/research isolation, JVM cycles and Mesh/cycle negative fixtures passed.
- Full functional command (`:core:test :rendering:test :lwjgl3:test :android:compileDebugKotlin :lwjgl3:terrainRendererArchitectureCheck architectureCheck --no-parallel --max-workers=1`): PASS. Result XML reports core 188/188, rendering 29/29 and desktop 30/30.

## Scope interpretation

Scoped Detekt and architecture gates pass independently of the repository-wide static analysis failure. The overall phase remains partially accepted because other behavioral/performance evidence gaps remain; this report does not waive them.
