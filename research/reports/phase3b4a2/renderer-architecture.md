# Phase 3B.4a.2 renderer architecture review

## Before

See `renderer-architecture-before.md`: the 410-line desktop screen owned scheduling, GPU resource lifecycle and accounting, rendering, overlays, HUD and metrics. Initial spatial-interest identity could be recorded before runtime readiness. Scheduler completion handoff could publish after close when a non-interruptible builder returned.

## After

See `renderer-architecture-after.md` for current ownership. GPU resource ownership/admission, CPU mesh lifecycle, queue fairness, spatial interest, terrain rendering, overlays, HUD presentation and bounded frame telemetry now have dedicated owners. Bootstrap interest publication and scheduler close publication have deterministic coverage. The screen composes services, coordinates input/camera/streaming, and passes an immutable per-frame HUD snapshot.

The scoped JVM dependency gate, cycle analysis and negative fixtures pass. Terrain renderer/viewer components are free of Detekt findings. Lifecycle tests cover R01–R18 plus bounded failure-history, failed-disposal and telemetry cases. Historical CPU measurements and an isolated pre-fix/final GPU admission comparison are documented.

## Remaining limits

The phase verdict remains partial. Direct reverse-direction input and close during the exact in-flight graphical state were not independently observed. Some graphics-context/publication fault combinations remain untested. The screen is still above the advisory 50–100 line target, modest historical mesh allocation increases remain unexplained, and full `check` stops at 290 existing `core` Detekt findings.
