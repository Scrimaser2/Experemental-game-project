# Shared Edges and Seam Status

Source sample coordinates are retained exactly in Double on the CPU; neighboring meshes use chunk-local offsets from these same canonical coordinates. Equal-resolution edges therefore use identical source elevations when their source snapshots share those samples.

Medium/far meshes use deterministic boundary transition fans and retain every source boundary coordinate. This gives all Render LODs the same piecewise-linear edge when neighboring source elevations match. CPU tests verify those edge polylines on all four sides plus upward triangle winding. No skirts are used. Existing source qualification and regional seams remain explicit; the renderer colors restricted chunks but does not smooth or bridge physical disagreements. CPU topology: TESTED. Actual mixed-LOD visual acceptance: NOT RUN because the running Java window was not exposed to the available inspection UI.
