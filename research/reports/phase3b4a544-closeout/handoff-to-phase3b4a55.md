# Handoff to Phase 3B.4a.5.5 Rendering

Date: 2026-12-21. Entry revision: `ab7f2878fd8e444af5d5cd47a959b20c7770a330`
plus this closeout branch. 5.5 has not been started here; no renderer change was
made in this phase.

## Starting state

- Protected core/research/numerical pins unchanged: architecture 813 classes /
  12 packages / 30 edges / 0 SCC; global pin 18/18, regional 163/163, RG01, RG05
  `UNSATISFIED_CONSTRAINTS`, RG07 crossings, headless pin plus six negative controls.
- Functional baseline 470 tests / 72 suites: core 288/46, research 123/12,
  rendering 29/6, lwjgl3 30/8; Android debug+release compile only.
- Root `check` is not green: exit 1 solely at `:rendering:detekt` with the seven
  inherited findings below. Performance statuses remain `BLOCKED_REPEATABILITY`,
  `NOT_PROVEN`, `DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6`.

## The seven Rendering Detekt identities (target 7 -> 0 without suppression)

From the fresh raw XML (`rendering/build/reports/detekt/detekt.xml`):

| Class/method | Finding |
|---|---|
| `MenuScreen.show` | CognitiveComplexMethod |
| `TileResolver.resolvePixmap` | CognitiveComplexMethod |
| `TileResolver.materialTile` | CognitiveComplexMethod |
| `TileResolver.drawTransitions` | CyclomaticComplexMethod + CognitiveComplexMethod |
| `TileResolver.drawCoastlines` | CognitiveComplexMethod + NestedBlockDepth |

## What 5.5 must discover and characterize first

- A real renderer runtime/GL context (headless GL or an actual LWJGL window) and
  real asset inputs; there is no device qualification here.
- Decoded pixel comparisons for rendered output, not file presence.
- Tile resolver behavior: material transitions and coastline ordering.
- Atlas lifecycle: texture/pixmap ownership, replacement and disposal.
- Menu show lifecycle and its resource ownership.
- Existing 29 renderer tests as the safety net; extend characterization before
  structural changes.

## Boundaries

`rendering -> core` dependency direction is preserved. Renderers consume immutable
domain snapshots and may not alter world truth. No hydrology or gameplay change is
part of 5.5. No performance campaign or speedup claim until 3B.4a.6; no root-green
claim until 5.6 actually runs the integrated check.
