# Architecture verification

`./gradlew architectureCheck` passed after production and focused-test commits.

Observed gate evidence:

- Automatically discovered 115 regional-generation production classes, including the new lake stages.
- Checked 106 core main/research source files and 712 compiled classes for the existing forbidden graphics dependencies.
- Regional-generation ownership/dependency checks passed.
- All four expected negative fixture categories were detected: forbidden research dependency, mutable routing-workspace publication, generator dependency, and logical cycle.
- Existing `ARCH-019` and `ARCH-022` checks passed.

The gate verifies dependency/ownership architecture. It does not establish physical lake qualification, every runtime ordering contract, full LK coverage, or performance equivalence. Behavioral requirements remain supported by direct tests and bounded characterization; gaps are listed in the acceptance matrix.

The permanent rule additions are in `AGENTS.md` and `docs/architecture/rule-matrix.md`; the compact package includes these documents, gate logs and fixture source.
