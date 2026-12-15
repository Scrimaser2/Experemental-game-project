# Headless runtime verification (ARCH-024, AUD-51-05)

## Pinned default (preserved verbatim)

- Separate JVM, seed 24301, world size 175, region 0,0 at 16,000 m / 250 m L1.
- `HEADLESS_PINNED_DEFAULT=seed=24301|size=175|status=PASS`
- Payload:
  `seed=24301|lakes=51|lake-owners=1229|nodes=12338|edges=11989|terminals=347|regions=484|partition=7ebc169c0f5eca7c5762d5b1759cfcf855c12efc29dbfc87efec72c98cad4e46|contract=1c6782d77ed976c3fc71e80fd76fdc205db73d39c78764ef5a7c3fc35a7faf4e|region=0,0:PASS|region-cells=4096`
- Fingerprint:
  `7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1`
- Arbitrary diagnostic seeds are printed but deliberately not pinned or
  qualified (unchanged semantics).

## Content inspection (AUD-51-05)

The launcher walks every runtime classpath entry:

- Directories: actual `.class` entries by relative path.
- JAR/ZIP archives: actual entries, with multi-release
  `META-INF/versions/<n>/` prefixes normalized; an unreadable archive is
  an offender (never treated as empty).
- Forbidden package prefixes: LibGDX, LWJGL, rendering, lwjgl3, Android
  adapter (`com.dungeonMaster.android`), AndroidX and `android.*` /
  `com.android.*` framework entries.
- Research/test-only identities: Gradle derives them from actual compiled
  `research`/`researchTest`/`test` outputs minus production-main identities
  (218 identities this revision) and passes the file to the launcher; a
  runner/test class copied into a neutrally named archive outside its
  build directory is rejected by content. Legitimate production classes in
  the historically named `terrainresearch` package (present in main) are
  not banned. `jdkgdxds` is not mistaken for LibGDX.
- The headlessTest launcher output is the only intentionally added
  verification artifact in the runtime.

## Controls (all executed in separate JVMs by `:core:headlessRuntimeQualification`)

| Control | Expected | Result |
|---|---|---|
| Pinned default run | PASS with exact payload/fingerprint | PASS |
| Wrong pinned fingerprint (system-property override) | FAIL detected | PASS |
| Graphics JAR (`org/lwjgl/...` entry) | FAIL detected | PASS |
| Neutral-named Android archive (`android/os/Bundle.class`) | FAIL detected | PASS |
| Neutral-named research archive (`TerrainResearch.class`) | FAIL detected | PASS |
| Neutral-named test archive (`ChunkStreamingTest.class`) | FAIL detected | PASS |
| Unreadable archive | FAIL detected | PASS |
| Permitted neutral archive (`org/example/Example.class`) | PASS | PASS |

Root ARCH-017 scope correction (AUD-51-05): the bytecode scan now covers
production outputs (`kotlin/main`, `java/main`, `kotlin/research`,
`java/research` — 757 files) instead of every directory under
`core/build/classes`, so verification-only detection strings are not
mistaken for production references. No production coverage was reduced.
