# Remaining qualification debt

## Performance evidence

- Native C repeatability failed the 5% time stability signal: wall max/min 1.61–2.51 and thread-CPU max/min 1.17–2.06; allocation was stable.
- Six primary C/A wall or thread-CPU intervals include values at or above 1.10. Three full-corpus blocks are too few to narrow the affected scenario intervals.
- High elapsed-time samples are not fully explained by thread CPU, JIT counters or GC notification overlaps. Concurrent Android emulator, VM/virtualization, browser and Codex activity was observed. The user elected to proceed under those conditions.
- The translated runtime differs in both JDK and architecture; it does not isolate translation.
- The benchmark/analysis tools contain absolute paths to this machine's JDKs and repository and are reproducible here, not yet portable configuration.

## Repository checks

- `architectureCheck`, 364 functional tests and Android compilation pass.
- `./gradlew check` remains blocked only by the existing Detekt findings (301 current full-module findings as scoped in the captured reports), with zero new normalized finding identities. This debt predates the benchmark-only change.
- Three interrupted attempt directories remain for audit. They are retained, not used in comparison calculations.

No production change or broad refactoring phase is warranted until a focused, repeatable measurement can distinguish the high variance from a revision-dependent effect. The exact final verdict remains `PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE`.
