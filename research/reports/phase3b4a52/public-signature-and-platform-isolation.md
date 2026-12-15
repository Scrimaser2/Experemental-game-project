# Public signature and platform isolation (ARCH-003/011/017/025)

## Mechanism

`:core:internalApiArchitectureCheck` runs two shared policies over all 617
Core-main classes with the member-aware classfile analyzer:

- **Public-signature policy** (`signature-policy.json`): every public
  field/method/constructor and class signature of every Core class is
  scanned in descriptor **and** generic `Signature` form (nested generic
  type arguments parsed correctly), plus superclass leakage. Forbidden
  prefixes: `com.badlogic.gdx.`, `org.lwjgl.`,
  `com.dungeonMaster.rendering.`, `com.dungeonMaster.lwjgl3.`,
  `com.dungeonMaster.android.`, `android.`
- **Platform-boundary policy** (`platform-boundary-policy.json`): no Core
  class may reference adapter packages (`lwjgl3`, `android`, `rendering`)
  in any member reference or declared type (ARCH-025/011 Core scope).
- Root ARCH-017 constant-pool scan retained over production main+research
  outputs (757 files), now provenance-scoped (AUD-51-05).

## Fixtures (same analyzer/policies as production)

| Fixture | Expected | Result |
|---|---|---|
| Domain-only public signature (`EffectiveHydrologyGraphV1`, `List<String>`) | ACCEPT | PASS |
| Direct `Mesh` field | REJECT (ARCH-003) | PASS |
| Nested generic `Map<String, List<Mesh>>` | REJECT (signature, not erased descriptor) | PASS |
| Class extending `Mesh` | REJECT (superclass leakage) | PASS |
| Desktop leak (`TerrainViewerLauncher` type in Core-like class) | REJECT (ARCH-025) | PASS |
| Streaming→rendering platform leak | REJECT (ARCH-025; also ARCH-002/005 evidence) | PASS |
| Android leak (`AndroidLauncher` + `android.os.Bundle`) | REJECT (platform + signature) | PASS |
| Reusable-runtime control (Core contracts only) | ACCEPT | PASS |

Production Core signatures and adapter references: clean.

## Scope honesty

ARCH-003 is promoted to PASS for its declared domain (authoritative Core
contracts) because direct, generic, inherited and nested signature leakage
are now enforced over the complete Core-main contract surface with
negative controls, backed by the broader ARCH-017 bytecode scan.
ARCH-011/025 remain PARTIAL at full-rule scope: platform modules
legitimately consume their own platform APIs, and their internal
framework-global usage, GPU ownership and composition-root discipline are
Phase 3B.4a.5.5 scope. No broad platform refactor was attempted here; no
new violation required one. Android variants analyzed: debug and release
Kotlin classes (see repository graph); packaged/minified artifacts are not
claimed.
