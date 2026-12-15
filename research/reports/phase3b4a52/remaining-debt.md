# Remaining debt and limitations

## Inherited, unchanged by design

- **Detekt debt (284 unique instances):** Core main 92, Core research 167,
  research module 18, rendering 7; aggregate report 238 (subset; report-level
  sum 263). Root `check` therefore still fails on exactly
  `:core:detekt`, `:research:detekt`, `:rendering:detekt`. Removal is
  Phase 3B.4a.5.3 (Core) / 3B.4a.5.4 (research) scope. This subphase added
  and removed zero findings (one line relocation documented).
- **Historical performance deferral:** routing `BLOCKED_REPEATABILITY`,
  lake `NOT_PROVEN`, deferral `DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6`
  preserved verbatim. Phase 3B.4a.6 owns the campaign.

## Architecture gaps remaining PARTIAL (full-rule scope)

- **ARCH-006/007:** canonical terrain/collision semantic independence has
  no static analyzer; collision subsystem is incomplete. → 3B.4a.5.3+.
- **ARCH-008/013/020/021:** composition-root construction discipline, GPU
  ownership, framework-global access allowlists, and allocation-owner
  extraction remain renderer/platform work. → 3B.4a.5.5.
- **ARCH-009 (scoped PASS, full PARTIAL):** internal-family owner policies
  cover Core geography/generation/spatial/streaming/runtime.terrain and
  the regionalstage/workspace families. Rendering/lwjgl3/research-module
  internal surfaces are not yet classified.
- **ARCH-010 (scoped PASS, full PARTIAL):** explicit logical direction
  policy is declared for Core; other modules carry identity logical layers
  plus the module DAG, not declared logical directions.
- **ARCH-011/025 (scoped PASS, full PARTIAL):** Core→adapter leakage is
  enforced with desktop/Android fixtures; platform modules' internal
  framework usage and transitive-leakage policy remain 3B.4a.5.5 scope.
- **ARCH-014:** not every authoritative spatial constant is centrally
  verified (unchanged).
- **ARCH-015 (scoped PASS, full PARTIAL):** declared scope is Core-main
  deterministic kernels. Rendering deterministic builders, reflection/
  dynamic-input limits, and externally-implemented injected deterministic
  services are documented static limits.
- **ARCH-023:** no production-runtime filesystem-output gate (unchanged).

## Analyzer limits (documented in enforcement design)

Reflection, dynamic class loading, native code, source-only inline behavior
without bytecode trace, and packaged/minified Android artifacts are outside
static proof. Android release *Kotlin classes* are analyzed; release
packaging/minification is not qualified.

## Parent phase

Parent verdict remains `PHASE_3B4A5_ARCHITECTURE_AND_STATIC_ANALYSIS_PARTIALLY_ACCEPTED`.
Next task: **Phase 3B.4a.5.3 — Core Production Complexity Reduction**
(meaningful elimination of the 92 Core-main Detekt findings,
subsystem-by-subsystem under the now-enforced architecture boundaries).
Not started here.
