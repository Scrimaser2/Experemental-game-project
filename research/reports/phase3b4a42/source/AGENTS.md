# Repository engineering rules

- Keep gameplay, geography, hydrology, terrain queries, and streaming framework independent. LibGDX/LWJGL are adapters in `rendering`, `lwjgl3`, and `android`.
- Keep authoritative world and terrain state out of renderers. Rendering consumes immutable domain snapshots and may not alter world truth.
- Maintain Gradle dependency direction: `core` has no project dependencies; `rendering -> core`; `research -> core, rendering`; `lwjgl3 -> core, rendering`; `android -> core, rendering`.
- Put research runners in `core/src/research` or the `research` module, reports in `research/reports/<phase>`, and generated output in ignored `research/build/artifacts/`.
- Keep new root entries within the documented repository layout. Do not regenerate large historical datasets without a concrete reason.
- Preserve qualification status and restricted physical-source semantics. A refactor does not qualify previously restricted geography.
- Keep mutable state ownership explicit; worker inputs must be immutable snapshots captured before submission.
- Keep queues and caches bounded. A failed bounded publication must be retried, retained, or surfaced; never ignore its result.
- Keep CPU mesh scheduling independently testable and GPU allocation, upload, replacement, and disposal on the graphics thread.
- Keep canonical terrain and collision independent of camera state, frame timing, and render LOD.
- Reuse authoritative immutable spatial and surface configuration instead of duplicating semantic values in adapters.
- Keep research runners in research source sets/modules and their generated output under ignored `research/build/artifacts/`.
- Do not add unrelated responsibilities to an existing component or grow a known God Object. Extract cohesive policy at real ownership boundaries.
- Preserve deterministic generation, arithmetic order, and traversal order unless a documented correctness fix requires a behavior change.
- Do not weaken architecture rules, thresholds, or suppressions to pass verification. Document narrow legacy exceptions with measured evidence and a remediation condition.
- Run `./gradlew architectureCheck` and `./gradlew check` before reporting architectural completion. Both include mandatory static analysis and architecture verification.
- Keep modules acyclic and use constructor injection/composition at actual replacement boundaries.
- Application screens coordinate rendering but do not own resource admission, caching, or GPU lifecycle policy.
- GPU resources have one authoritative owner; admission reservations include candidate allocations and temporary replacement overlap.
- Worker tasks capture immutable inputs, and late results cannot reactivate disposed sessions.
- Equivalent mesh requests remain deduplicated until terminal publication or disposal.
- Bounded queues must surface, retain, or retry saturation; renderer policies must be testable without graphics initialization.
- Render LOD changes presentation only and must not change authoritative terrain.
- Spatial location is not content identity; world, source and surface revisions participate in cache invalidation.
- Canonical terrain remains independent of rendering and simulation consumers.
- Every mutable lifecycle has one authoritative owner; worker tasks capture immutable inputs and bounded completion publication has explicit backpressure.
- Runtime generations isolate obsolete requests; required and prefetch interests have distinct semantics, and consumers cannot silently invalidate each other's interests.
- Resource accounting covers pending and resident ownership; unsupported geography remains explicitly restricted.
- Architecture checks automatically discover new production classes in their declared package scopes.
- Characterize deterministic geographic and hydrologic outputs before mathematical extraction; record source revision, configuration, seed, region, canonical identities, and compared physical fields.
- Preserve canonical identities, arithmetic and traversal order, random consumption, and qualification semantics during structural generation changes.
- Keep computational orchestration separate from mathematical kernels; introduce stage boundaries only at cohesive ownership contracts.
- Give large primitive buffers an explicit owner, mutation scope, and publication/transfer boundary. Shared workspaces must have a narrow, named computational purpose.
- Research evidence collection must not modify authoritative generation; production physical validation must run without research exporters or campaign code.
- Automatically include every new geographic and hydrologic production stage in architecture verification, and exercise representative forbidden-dependency fixtures.
- Evaluate allocation and throughput costs when adding abstractions to hot computational paths; retain primitive arrays and stable traversal where they are appropriate.
- Estimate resource reservations across active, restricted, cached, completed-unpublished and in-flight ownership without counting shared snapshots twice.
- Temporary capacity exhaustion must be represented as deferred work and reconsidered when capacity changes; only configuration-inadmissible work is a permanent admission failure.

## Numerical routing and refactoring

- Local computational functions must receive the state they use explicitly; they must not capture unrelated mutable generation state.
- A computational workspace has one cohesive responsibility, one mutable owner, and an explicit lifetime and publication boundary.
- Routing mutations that affect route anchors, ports, destinations, terminals, or mandatory edges must preserve their established relationships through an explicit owner operation.
- Structural refactoring of numerical generation requires deterministic baseline-versus-candidate characterization; cache-mode equality and repeated-run equality are separate claims.
- Preserve mathematical execution order, arithmetic order, traversal order, and repair termination semantics during extraction.
- Do not hide complexity by mechanically moving a monolithic algorithm to another class or method; report the complexity of the full extracted subsystem.
- New geographic and hydrologic production components must be automatically discovered by architecture checks, with representative forbidden-dependency fixtures.
- Verified refactoring checkpoints must record their exact source revision and reproducible verification evidence.
- A published routing result must not retain its mutable workspace. Large arrays and collections may transfer by reference only when the workspace drops every alias and later consumers treat the transferred data as read-only.
- Verify routing request-order independence separately from cache-mode equivalence; each independent order uses a fresh provider/world context, and retained publication stability is asserted after later requests.
- Directly characterize routing mutation and repair failure behavior, including bounded attempts and intentionally preserved partial mutations; do not assume failures roll back state.
- Compare performance on matched revisions, harnesses, environments, and per-case execution modes. Keep raw samples and report inconclusive results as inconclusive.

## Regional lake orchestration

- Preserve authoritative logical lake identities through regional footprint, terminal, spillway, graph, and snapshot stages.
- Keep lake geometry, shared routing mutation, water accounting, and qualification as explicit responsibilities with bounded contracts.
- Preserve the interleaved feedback order: base drainage, measured spillway imports, conditional drainage recomputation, routing repair and publication, then shoreline and bathymetry work.
- Treat imported lake flow as a coupled mutation of routing imports, terminal expectations, and lake attribution; do not double-count logical lake flow as terrestrial discharge.
- Keep authoritative footprint selection separate from independent terrain-threshold flood measurement.
- Wet bed correction and dry terrain reconciliation share the configured hydrology displacement budget.
- Preserve ordered first-failure lake diagnostics and unsupported-geometry outcomes during structural changes.
- Publish completed lake values without retaining mutable preparation or routing workspaces; transfer large arrays only with explicit ownership.
- Structural lake orchestration changes require deterministic baseline-versus-candidate evidence; owner-approved historical performance deferral remains a deferral, not a pass.

## Global and regional hydrology decomposition

- Global basin preparation, terrestrial runoff accumulation, basin cascade orchestration, effective-graph construction, and graph flow propagation are distinct responsibilities with explicit input/output contracts.
- Conservative and legacy effective-graph policies remain separate where their source, loss, terminal, endorheic, overflow, or lake-volume behavior differs.
- Independent graph identity, quantity, topology, node/world balance, spatial path, and world source-ownership validation reconstructs evidence from graph/world inputs; it does not trust a solver's residual as proof.
- Regional ownership and physical transfer reconstruction preserve canonical parent-cell, transfer and crossing identities. Logical lake accounting remains nonspatial and does not become a physical boundary port.
- Regional partition/contract materialization, drainage topology, terrain conditioning, flow accumulation, generic regional flow evidence, and lake-specific flow corrections retain explicit boundaries.
- Preserve existing iteration order, priority queue ordering, arithmetic and summation order, thresholds, failure text, result statuses and partial failure arrays during structural extraction.
- A published graph, partition, contract, drainage or regional snapshot must not retain an active mutable preparation or routing workspace. Large primitive buffers keep a named owner and explicit publication/transfer boundary.
- RegionalTerrainGenerator coordinates specialized stages and interleaved feedback. Do not hide its remaining complexity by relocating the full coordinator or creating a universal hydrology context.
- Characterize global results, partitions and regional outputs on the exact baseline before refactoring. Keep global differential equality, cache-mode equality, request-order independence, repeated-run determinism and retained-result stability as separate claims.
- Architecture checks automatically discover new hydrology production classes and execute representative compiled forbidden-dependency fixtures. Documentation does not replace those checks.
- Preserve historical routing performance `BLOCKED_REPEATABILITY`, lake performance `NOT_PROVEN` and the owner-approved deferral to Phase 3B.4a.6. A deferral is not measured success and does not cover a newly demonstrated regression.
