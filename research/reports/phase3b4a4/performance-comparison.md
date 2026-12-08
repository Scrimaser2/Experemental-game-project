# Performance comparison

**NOT RUN.** No comparable pre/post timing samples were captured for global initialization, hydrology, regional generation, drainage, lake processing, or warm provider access. The extraction keeps the same two `DoubleArray` allocations and sampling loop order, but that is a code-level allocation observation, not a measured throughput result. No no-regression performance claim is made.
