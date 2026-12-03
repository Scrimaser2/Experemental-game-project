# ADR 0003: Runtime and research separation

Status: accepted for Phase 3B.4a

Production source sets exclude CPU research runners and artifact exporters. Research tools consume runtime contracts and write under ignored `research/build/artifacts/`; historical evidence stays in `research/reports/<phase>/`. SUMMARY remains the default export policy. Historical datasets are not regenerated during ordinary build or gameplay.

Consequences: research Gradle tasks remain explicit. Several historical runner defaults still refer to legacy paths and require migration before full reproducibility can be claimed; archive reports must not imply that path migration is complete until those workflows are individually smoke-tested.
