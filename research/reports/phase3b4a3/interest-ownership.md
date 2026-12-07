# Interest ownership

Each `InterestSourceId` registers one bounded `SpatialInterest`. Candidate selection unions compatible profiles and preserves required versus prefetch semantics and priority. Reconciliation shares requests and snapshots while one consumer remains interested; profile differences remain distinct request keys. `maximumInterestSources` bounds registration. Existing tests cover overlapping consumers and required-to-prefetch transitions; removal of one shared consumer lacks an isolated full lifecycle assertion.
