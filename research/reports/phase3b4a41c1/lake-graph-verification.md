# Lake graph integration evidence

`RegionalLakeGraphIntegrationTest` invokes the actual `RegionalLakeGraphIntegration` component and then inspects its graph and validator result.

The fixture asserts logical lake nodes, physical port nodes, spillway outlet node, shoreline inflow edges, spillway edges, canonical cascade ID, directions and annual volumes. It verifies physical output subtracts cascade attribution, inbound volume uses measured import precedence, adaptive route entry wins over transfer/crossing child fallback, and physical transfer child then crossing child are used in fallback order. Exactly `1e-9` is omitted; `Math.nextUp(1e-9)` is emitted. A second fixture verifies exact ordering of multiple-outlet and cycle validator issues.

The independent graph assembly and validator remain unchanged; the production integration component owns the tested graph projection.
