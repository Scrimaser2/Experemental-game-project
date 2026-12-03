# Coordinate Precision Policy

Authoritative horizontal coordinates and chunk bounds remain Double meters from the southwest world origin. CPU meshes store positions relative to the owning chunk origin; GPU vertices use Float for local coordinates only. The viewer subtracts camera focus in Double on the CPU and passes the resulting small translation to the model transform. Render origin changes do not feed back into `ChunkKey`, provider identity, or content fingerprints.

The focused test exercises a 0.375 m delta near 350 km and confirms that camera-relative conversion retains it. Elevation is converted to Float as a local vertical coordinate; no world-scale vertical origin rebasing is currently needed for the bounded prototype.
