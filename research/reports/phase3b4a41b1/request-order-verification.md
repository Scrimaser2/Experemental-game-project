# Request-order verification

The harness executes forward, reversed, and fixed-shuffled orders. It constructs a fresh provider/world context for each independent order, while requests within one order share a provider. All sequences report zero cache hits and one generation per unique region, so equality is not a cache-mode proxy.

Three groups are covered: seed 24301 regions `(10,19)`, `(10,18)`, RG06 edge `(21,0)`, `(20,0)`; seed 285101 RG07 source/destination/transit `(11,16)`, `(12,15)`, `(12,16)`; seed 229668 restricted `(13,18)`, `(13,19)`. Each per-region fingerprint is identical under all three orders; 27/27 region/order keys match A/B/C. RG07 retains `raster:22495:22321`; restricted status remains `UNSATISFIED_CONSTRAINTS`.

A/B/C test suite durations were 233.002 s, 234.257 s, and 271.192 s; those are not per-generation performance measurements. Full XML observations and hashes are in `characterization/request-order-observations.md`.
