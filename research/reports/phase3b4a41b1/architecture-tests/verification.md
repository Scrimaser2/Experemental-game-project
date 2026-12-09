# Architecture gate evidence

Command: `./gradlew architectureCheck --no-daemon --console plain` — **PASS** on final source `08661c4` and final characterization `b66048f`.

The task discovered 75 production JVM classes in the regional-generation package scope and analyzed 671 compiled classes across 97 core main/research source files. Project direction and root layout rules passed. Jdeps checks verified that `RegionalRoutingResult` and `RegionalSnapshotAssembler` do not depend on `RegionalRoutingWorkspace`.

The four source fixtures in `../negative-fixtures/src/` exercise forbidden research dependency, workspace in snapshot publication, generator orchestration dependency, and a forbidden logical cycle; the task detected all four. `core-build.gradle` is the exact task/rule source used. This evidence is scoped to the current architecture task and does not imply full qualification of other subsystems.
