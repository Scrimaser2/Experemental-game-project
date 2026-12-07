# Coordinate contract

`WorldSpatialConfig` is the authoritative extent and dimension input; `WorldCoordinateSystem` maps positions to region/chunk coordinates, computes grid positions and handles exact maximum-world ownership and partial edge chunks. `ChunkStreamingConfig` derives from that contract and rejects divergent dimensions. Tests cover closed maximum edge, non-default dimensions and boundary mapping. Broader four-way corner/negative-invalid coordinate corpus is not fully reported as complete.
