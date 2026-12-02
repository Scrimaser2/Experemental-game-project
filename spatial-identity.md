# Spatial Identity and Content Revision

## World identity

`worldId` identifies the canonical world instance; `configurationId` identifies authoritative source-generation configuration. These are stable caller-supplied values and must not encode cache state, request order, object identity, or render sampling LOD.

## Spatial partition identity

`partitionId` identifies physical partition shape/alignment and coordinate schema. Current form: `square:<chunkSizeM>m@0,0`; the identity also includes schema version 2. Thus equal integer keys in 250 m and 500 m grids are distinct physical territories.

## Chunk identity

`stableId = SHA-256(schemaVersion | worldId | configurationId | partitionId | key.x | key.y)`. Sample spacing is deliberately absent. Changing only sample resolution keeps the physical chunk identity; changing chunk size changes the partition namespace.

## Content revision

`spatial-content-v3` is separate from identity. It serializes exact bounds, dimensions and absolute sample coordinates, both elevation arrays, source graph revisions/status/scope, capabilities, all exposed water metadata/geometry/ownership/visibility/clipping, and adaptive node/route-vertex observations. Numeric values use raw IEEE-754 bits; strings and collections use explicit lengths/counts and canonical ordering. Null/unavailable values differ from numeric zero. Timing, cache statistics, and request order are excluded.

Future persistent modifications should reference canonical world positions and stable world/feature identity, not chunk residency or the current LOD. Persistence is not implemented here.
