# Architecture checks

`./gradlew architectureCheck` passed after the extraction and again during repository `check`.

The regional-generation boundary automatically analyzed 70 fully qualified compiled production classes. Other discovered scopes were spatial 74, streaming 36, regional provider 2, and canonical terrain 21. The gate passed framework/renderer/research dependency rules and repository-wide classpath checks.

All three negative fixtures were detected:

1. Regional-generation class depending on a forbidden research component.
2. Routing component depending on `RegionalTerrainGenerator` orchestration.
3. Forbidden logical dependency cycle.

`core/build.gradle` contains the production gate and fixture source. `docs/architecture/rule-matrix.md` is included. These checks verify static dependency boundaries; workspace mutation ownership is covered by tests and code review, not inferred from architecture scanning.
