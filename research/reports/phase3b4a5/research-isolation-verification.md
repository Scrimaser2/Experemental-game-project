# Research isolation verification (ARCH-004, ARCH-018, ARCH-023)

## Module and classpath isolation

- Production module dependency allowlist (`architectureCheck`): `research` depends on `core` and
  `rendering`; no production module depends on `research`. Direct and resolved project components
  are checked on JVM and Android production compile/runtime configurations.
- Core research code lives in the separate `src/research` source set with its own configurations;
  `src/main` does not compile against it.
- Compiled-scope `jdeps` rules reject research references from geography and regional generation.
  Negative fixtures for `regionalstage -> terrainresearch` and
  `geography -> terrainresearch` are compiled and detected by the same analyzer.
- Renderer architecture gate rejects research tooling references from `TerrainRenderer` bytecode.

## Research output policy

Research runners such as `TerrainResearch` write under `research/build/artifacts/<id>` by default
and accept explicit `--out`/`--report-out` directories. `ResearchArtifactPolicy` gates export
budgets. Generated research output stays in ignored build directories.

## Limits

ARCH-023 remains PARTIAL: there is no runtime gate that prevents a production numerical entrypoint
from writing to a research output destination. The current policy evidence is source-level
convention plus the module boundary, not a production filesystem-output interceptor. Adding one
requires a real runtime policy owner; a blanket filesystem ban would incorrectly forbid future
gameplay persistence.
