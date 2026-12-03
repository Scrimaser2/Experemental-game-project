# ADR 0002: Canonical terrain surface

Status: accepted for Phase 3B.4a

Terrain queries and CPU mesh generation share one immutable surface config and per-chunk surface instance. Camera elevation policy stays in the desktop adapter. Surface content identity includes source chunk revisions, feature anchors, config values and algorithm version. Source-region transitions without explicit seam qualification remain restricted. Detail attenuation and the squared-sine mask preserve the established synthesis behavior; the mask suppresses grid-aligned lines, and linear feature attenuation reaches zero at the protected point.

Consequences: materialization resolution is a rendering/query policy and must not redefine canonical source identity. The physical river route limitation remains inherited and must not be hidden by inferred geometry.
