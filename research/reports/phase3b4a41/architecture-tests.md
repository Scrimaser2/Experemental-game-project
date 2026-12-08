# Architecture verification

`core/build.gradle` extends the existing jdeps architecture task with a discovered production scope for `com/dungeonMaster/geography/regionalstage`. The scope is required to be non-empty and rejects research, rendering and platform dependencies. Final run discovered 19 fully qualified stage JVM classes; source/bytecode classpath checks and module edge checks passed.

The task compiles `ForbiddenStageFixture.java`, which places a regional-stage-package class with a field of type `ResearchArtifactPolicy`, runs the same jdeps class analysis, and requires the `com.dungeonMaster.terrainresearch` dependency row. It was executed and detected successfully. The fixture source is retained under `negative-fixtures/` in the archive.

Command: `./gradlew architectureCheck --no-daemon --console plain` — **PASS**.
