# Architecture verification

`./gradlew architectureCheck --no-daemon --console plain` passes. It discovers 75 production JVM classes in the regional-generation scope and analyzes 671 compiled classes across 97 core main/research source files. Project direction and root layout pass. Jdeps confirms `RegionalRoutingResult` and `RegionalSnapshotAssembler` do not depend on `RegionalRoutingWorkspace`.

Negative fixtures detect all four categories: forbidden research dependency, workspace in snapshot publication, generator orchestration dependency, and forbidden logical cycle. The actual `core/build.gradle` rules and fixture sources are retained. Current results: core 221/221, rendering 29/29, lwjgl3 30/30, research task succeeds with no configured test suites, Android debug Kotlin compile passes. Android emits SDK XML v4/tooling-v3 compatibility warning. `check` fails only on inherited Detekt findings; see `static-analysis.md`.
