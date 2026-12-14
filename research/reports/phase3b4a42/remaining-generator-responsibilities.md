# Remaining RegionalTerrainGenerator responsibilities

`RegionalTerrainGenerator.generate` remains the coordinator because the order is interleaved: authoritative destination preparation precedes workspace adoption; transit and parent routing precede base drainage; base drainage feeds lake spillway measurement and conditional recomputation; bounded repair publishes routing ownership before shared-boundary conditioning, shoreline/bathymetry work, generic diagnostics, qualification and snapshot assembly.

The following numerical or policy ownership has moved out of the coordinator:

- Parent/child and zone anchor ownership: `RegionalParentChildOwnershipPreparation`.
- Boundary terminals and parent destinations: `RegionalBoundaryFlowPreparation`, `RegionalParentTerminalPreparation`, `RegionalParentDestinationPreparation`; lake override remains in `RegionalLakeRoutingDestinationIntegration`.
- Drainage topology, conditioning selection and accumulation: `RegionalDrainageTopology`, `RegionalDrainageConditioning`, `RegionalDrainageFlowAccumulation`, orchestrated through `RegionalDrainageResolution`.
- Shared-boundary elevation policy: `RegionalSharedBoundaryConditioning`.
- Generic source budget and destination mismatch details: `RegionalSourceBudgetEvidence`, `RegionalDestinationMismatchDiagnostics`.
- Lake cascade correction vs generic flow measurements: `RegionalLakeFlowEvidenceBuilder` and `RegionalFlowEvidenceBuilder`.
- Connector elevation validation and ordered failure text: `RegionalConnectorElevationQualification`, `RegionalFailureMessageAssembly`.
- Canonical final physical port construction: `RegionalPhysicalPortPublication`.
- Snapshot record construction remains owned by `RegionalSnapshotAssembler`.

The coordinator still assembles many explicit stage request objects, handles early terminal/destination/routing conflicts with stage-specific partial results, retains the exact feedback order, invokes qualification authorities, and forwards completed values to the snapshot assembler. Current measured method size is 450 Detekt LOC, cognitive complexity 36 and cyclomatic complexity 37. These exceed the preferred 250–350 LOC method range and Detekt thresholds, but the remaining code is coordination, not the previously mixed global graph, partition or drainage mathematics. Moving the whole method would merely relocate this complexity and was not done.

No substantial target computation listed in Part A remains inside the coordinator. The residual is a large orchestration body and incomplete direct test coverage for some RO scenarios, not a missing stage owner. Overall phase verdict remains partial because GH25/RP24 and selected detailed edge cases are not proven, and current performance is unqualified.
