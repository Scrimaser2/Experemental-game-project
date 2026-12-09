# Bounded drainage repair qualification

`RegionalDrainageRepairCoordinator` retains the established 16-attempt maximum. The fixture seam is internal and null by default; production still uses the normal route construction and `RegionalDrainageResolver`. A direct test asserts 16 attempts and no seventeenth invocation.

Entry guards cover: no compatible physical source parent, expected destination not an active terminal, transferable amount at/below the established minimum, and volume above available runoff tolerance. A successful fixture transfers a mismatched physical source to the expected terminal and converges. Failed route construction and a route that misses its target both exit before transfer. A later drainage failure after a successful transfer retains the historical partial mutation and is tested as such.

No attempt budget, route budget, tolerance, or termination semantics were increased. The optional repair diagnostic is retained in internal `RegionalRoutingEvidence` and does not alter public status/message/qualification semantics.
