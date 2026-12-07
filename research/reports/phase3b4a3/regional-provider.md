# Regional provider

The spatial dependency resolver deduplicates/sorts region dependencies before `CachedRegionalTerrainProvider` access; the provider remains responsible for one initialized world context and bounded synchronized region caching. Provider mathematical and hydrology internals were not changed, and no parallel regional generation was introduced. The focused benchmark reuses one initialized provider context and measures warm access; concurrent access, failure, eviction and independent nonblocking telemetry behavior were not comprehensively re-audited in this phase.
