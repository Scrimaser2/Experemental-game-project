# Phase 3B.4a.2 renderer architecture review

## Before

See `renderer-architecture-before.md`: the 410-line desktop screen owns scheduling, GPU resource lifecycle and accounting, rendering, overlays, HUD and metrics. Initial spatial-interest identity could be recorded before runtime readiness. Scheduler completion handoff could publish after close when a non-interruptible builder returned.

## After (implemented subset)

`InterestPublicationTracker` records only successful submissions and is reset on runtime activation. `CpuTerrainMeshScheduler` now performs bounded completion offers guarded by closed state and exposes worker termination observation. The focused tests cover these two corrections.

## Not completed

GPU ownership/admission, render decomposition, failure semantics, queue fairness, renderer dependency tests, negative fixtures, scoped Detekt cleanup, and performance comparison remain outstanding. The screen still directly owns terrain Mesh resources; no renderer acceptance is claimed.
