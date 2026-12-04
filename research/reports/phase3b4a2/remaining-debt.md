# Remaining debt

- Extract responsibilities from the 410-line `TerrainViewerScreen` into a thin screen and cohesive session/components.
- Add a single GPU resource owner/device port and make count/estimated-byte admission include temporary replacement overlap.
- Make LOD replacement transactional and handle creation/upload/disposal failures explicitly.
- Prevent GPU queue head-of-line blocking and expose deferred/permanently inadmissible work.
- Add deterministic R01–R18 lifecycle tests, including all bootstrap races and fake GPU failure modes.
- Add renderer-specific architecture dependency checks and executable negative fixtures.
- Resolve scoped rendering and desktop Detekt findings without changing thresholds or broad suppressions.
- Record comparable performance samples and resource/queue high-water marks.
- Run graphical smoke test or provide the exact manual procedure; no screenshots exist.
- Finish the complete archive and separately exported reports.
