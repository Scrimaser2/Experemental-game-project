# Verification record

Post-refactor offline Gradle command (Gradle 9.5.1):

```bash
./gradlew architectureCheck :core:test :core:researchTest :rendering:test :lwjgl3:test
```

Outcome: `architectureCheck` passed. The root test XML contains 30 suites, 269 tests, zero failures/errors across `core:test`, `core:researchTest`, `rendering:test`, and `lwjgl3:test`. This is a separate Gradle test JVM with core runtime dependencies; it does not initialize LibGDX or a graphics context. Coverage includes actual world/provider generation, spatial contract and chunk logic, surface queries, streaming lifecycle tests, and CPU mesh tests. Some streaming tests use a controlled materializer fixture.

Android compilation and graphical launch are separate checks and are not implied by the command above. No standalone static analyzer or pre/post performance benchmark was run. Existing XML is evidence for the test counts; the initial compile attempt failed during package migration and the corrected rerun passed.

Android adapter: `:android:compileDebugKotlin` completed after setting `compileSdk = 36`, required by the resolved `androidx.core:core:1.17.0`. One offline attempt lacked the AAPT2 artifact; the online retry completed and generated `AndroidLauncher.class`. Android Studio/SDK emitted a non-fatal SDK XML version warning.
