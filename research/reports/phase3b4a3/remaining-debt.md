# Remaining debt

- Complete S01–S28 with the specific saturation, aging, shutdown, multi-consumer removal, seam qualification and telemetry stress cases listed as partial in [acceptance-matrix.md](acceptance-matrix.md).
- Run a real-provider streaming path across stationary readiness, movement reversal, teleport, region boundary, eviction/return, restricted territory, deferred progress and runtime replacement.
- Isolate the composite async streaming benchmark's ~141% caller-thread allocation increase and ~26% median time increase; do not treat it as an isolated completion publisher cost.
- Archive a representative before/after content/surface/collision corpus.
- Run a graphical viewer smoke test if a graphics-capable runtime is available.
- Repository `check` remains blocked by 277 core Detekt issues (132 in `detektMain`); scoped spatial/streaming/provider production files have zero findings.
- Regional provider mathematical internals remain unchanged, and provider orchestration was not split further without an independently demonstrated ownership boundary.
