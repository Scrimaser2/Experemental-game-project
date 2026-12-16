# Remaining debt - Phase 3B.4a.5.3

Explicit residual debt after this subphase (nothing below is claimed done):

1. **Research Detekt debt (Phase 3B.4a.5.4):** 167 Core research-source-set findings +
   18 standalone Research-module findings remain (expected final counts verified in
   Checkpoint H). Updating research consumers for the necessary API migrations was done;
   research workflow redesign was not.
2. **Rendering/platform debt (Phase 3B.4a.5.5):** 7 Rendering findings and the renderer /
   collision / GPU-ownership partial rules (ARCH-006/007/008/013/014/020/021/025 scoped
   parts) remain.
3. **Parent phase acceptance (Phase 3B.4a.5.6):** still requires a green root `check`
   (blocked only by the inherited non-main Detekt debt above) and the full 25-rule
   closure assessment. This subphase does not promote the parent verdict.
4. **Performance campaign (Phase 3B.4a.6):** routing `BLOCKED_REPEATABILITY`, lake and
   current-hydrology `NOT_PROVEN`, deferral `DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6`
   preserved verbatim; no benchmark campaign was run.
5. **ARCH-015 scoped limits:** method-site allowlist is not a data-flow taint proof;
   hierarchy resolution for forbidden-owner subclasses is not implemented (none exists in
   Core main); reflection/dynamic and rendering deterministic builders are unqualified.
6. **ARCH-009 scoped limits:** internal functions/properties are inventoried but not
   class-protected; adapter-module internals unclassified.
7. **ARCH-012 scoped limits:** minified/packaged Android artifacts and dynamically
   generated code are unexamined; combined repository graph uses android:debug as its
   explicit representative (release is analyzed as its own scope).
8. **Legacy coverage limit:** `UNSUPPORTED_TERMINAL` absent from the three-seed corpus
   (pre-existing; the byte-identical comparison covers exactly the observed surface).
9. **API compatibility:** the ten grouped migrations are source-breaking for any
   hypothetical out-of-tree consumer of the old public signatures (none exists in-tree);
   binary compatibility is not claimed.
10. **Documentation debt:** the 5.2 prose fixture count (20 logical scenarios) remains
    uncorrected in the historical 5.2 report by design; this subphase's reports carry the
    reconciled count. `docs/architecture/rule-matrix.md` historical sections are preserved;
    the 5.3 scoped update must be appended there at final assembly if the owner wants it in
    the living matrix (evidence here is authoritative for this subphase).
