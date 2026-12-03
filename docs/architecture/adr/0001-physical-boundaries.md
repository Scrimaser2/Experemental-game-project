# ADR 0001: Physical module boundaries

Status: accepted for Phase 3B.4a

The engine uses Gradle modules where compile-time enforcement materially helps: `core` owns authoritative computation and runtime contracts; `rendering` adapts those contracts to LibGDX; `lwjgl3` and `android` are composition/platform adapters; `research` owns graphics diagnostic tools. Existing CPU research runners remain in separate non-production core source sets to preserve reproducibility without entering runtime artifacts. The root `architectureCheck` rejects forbidden project edges.

Consequences: package-level changes may require explicit imports; rendering tests that construct internal core fixtures use Kotlin friend paths. The current gate checks project edges and core references but does not yet provide a package-level bytecode graph or complete ARCH negative fixtures.
