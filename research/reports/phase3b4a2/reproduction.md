# Reproduction and verification

From the repository root:

```bash
./gradlew :rendering:test :lwjgl3:test --no-parallel --max-workers=1
./gradlew architectureCheck --no-parallel --max-workers=1
./gradlew :rendering:detekt -x :core:detekt --no-parallel --max-workers=1
./gradlew :lwjgl3:detekt -x :rendering:detekt -x :core:detekt --no-parallel --max-workers=1
./gradlew architectureCheck check --no-parallel --max-workers=1
./gradlew :android:compileDebugKotlin --no-parallel --max-workers=1
./gradlew :lwjgl3:runTerrainViewer
```

Observed at implementation `2773efc5995d731f9e1e8a0aad0422e35cb2db5e`: rendering 17 tests pass; lwjgl3 8 pass (including 3 latch-controlled bootstrap tests); architectureCheck passes ARCH-002/016/017, ARCH-019 and ARCH-022; scoped Detekt reports no terrain viewer findings but fails on existing unrelated findings; `check` stops at core Detekt (290 findings). Android compileDebugKotlin passed in the same final focused invocation. Graphical launch was attempted. The Mac was locked; GLFW failed in glfwGetMonitorPos with a null monitor before window creation, so graphical acceptance is NOT_RUN and no screenshot exists. Unlock the Mac, rerun the documented command, and follow the manual procedure below.

Manual graphical procedure: start viewer and wait stationary for terrain; cross several chunk boundaries; change altitude; exercise all three LODs; reverse rapidly; teleport; inspect restricted terrain and count/estimated-byte/queue HUD; close while work is pending. Record screenshots and machine/JVM details. Do not interpret absence of observation as a pass.
