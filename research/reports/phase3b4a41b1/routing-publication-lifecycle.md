# Routing publication lifecycle

The actual execution sequence is:

1. Boundary/source allocation establishes destinations, terminals, source volumes, and port ownership.
2. The generator creates `RegionalRoutingWorkspace` plus `RegionalRoutingInput`.
3. Transit/adaptive routing and compatible edge reuse run.
4. Parent receiver routes are embedded, including collapsed parent anchors.
5. A route conflict returns the established failure result; no successful aggregate is published.
6. Fixed downstream edges are derived and typed terminal/anchor arrays are aligned.
7. Base drainage resolves against the mutable workspace state.
8. Measured lake spillway volume may be added to imported flow; drainage runs again when necessary.
9. Bounded source repair may route a local source and rerun drainage.
10. Only after repair completes does `publish` transfer routing state and retire workspace roots.
11. Diagnostics, validation and snapshot assembly read `RegionalRoutingResult`.

The workspace remains an intermediate owner during transit, parent embedding, terminal alignment, lake spillway contribution, and repair. Publication was not moved before those legitimate mutations. The final snapshot assembler is a value mapper and cannot access the workspace.
