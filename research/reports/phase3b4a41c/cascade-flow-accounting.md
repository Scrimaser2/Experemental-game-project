# Cascade flow accounting

The decomposition preserves the separation between terrestrial routed discharge and logical lake transfers.

- Cascade transfers are indexed by authoritative parent raster segments and canonical physical crossing IDs.
- A crossing attributed to a lake cascade uses the existing 1 m³/year allowance and canonical physical port ID.
- `RegionalLakeFlowEvidenceBuilder` computes cascade port/terminal evidence from the completed routing result and drainage observations.
- `RegionalLakeWaterBalance` combines physical land terms with lake accounting inflow/outflow while excluding spillway imports already represented in route accumulation and excluding lake terminals from terrestrial terminal discharge.
- Graph integration receives logical lake inflow/outflow values separately from physical crossing identity.

## Executed evidence

`RegionalLakeOrchestrationTest` checks canonical crossing attribution, cascade-aware port measurement, no duplicate source-lake terminal flow, and a water-balance fixture where 5 m³/year of imported spillway volume is removed from the accounting duplicate. Assertions cover accounting in/out, physical net input, routed lake-node input, total incoming, total outflow, and residual.

This fixture verifies accounting mechanics. Its residual is an observed fixture result, not a claim that every physical lake closes conservation. `RegionalLakeContractTest` retains broader graph, flow-source, cascade, and conservation contracts. The full LK/general corpus remains incomplete.
