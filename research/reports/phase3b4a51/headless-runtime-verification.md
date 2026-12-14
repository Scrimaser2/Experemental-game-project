# Headless runtime verification (ARCH-024)

Task: `:core:headlessRuntimeQualification` (separate `headlessTest` source set,
separate JVM, wired into Core `check`). JVM: Eclipse Adoptium 21.0.6
(`HEADLESS_JAVA=21.0.6 vendor=Eclipse Adoptium`). Graphics are never initialized.

## Pinned default result (enforced in-process)

For the established default (seed 24301, world 175, region bounds first =
0,0, region 16,000 m, L1 cell 250 m, `HydrologyConfig()` defaults) the launcher
now asserts, before printing:

```text
HEADLESS_RESULT=seed=24301|lakes=51|lake-owners=1229|nodes=12338|edges=11989|terminals=347|regions=484|partition=7ebc169c0f5eca7c5762d5b1759cfcf855c12efc29dbfc87efec72c98cad4e46|contract=1c6782d77ed976c3fc71e80fd76fdc205db73d39c78764ef5a7c3fc35a7faf4e|region=0,0:PASS|region-cells=4096
HEADLESS_FINGERPRINT=7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1
HEADLESS_PINNED_DEFAULT=seed=24301|size=175|status=PASS
```

Region status `PASS` is asserted explicitly; the pin applies only to the default
configuration (arbitrary diagnostic seeds print but are not compared).

## Classpath inventory and negative controls

`requireGraphicsFreeClasspath()` now classifies every actual runtime entry:
directories are walked for `.class` entries and JARs are listed, checking for
`com/badlogic/gdx/`, `org/lwjgl/`, `com/dungeonMaster/rendering/` and
`com/dungeonMaster/lwjgl3/` class entries (prefixes assembled at runtime so the
launcher's own bytecode stays ARCH-017-clean), with artifact-name/path checks
retained as a secondary signal (`jdkgdxds` correctly not matched). Each entry is
printed as `HEADLESS_RUNTIME_ENTRY kind=… path=… classes=…`, distinguishing the
verification launcher's own output directory from production runtime entries;
the production runtime in the final run consists of the Core main classes dir
(617 classes) plus kotlin-stdlib/squidgrid/annotation jars, all graphics-free.

Negative controls executed by the Gradle task in separate JVMs on every run:

1. Wrong pinned fingerprint (`-Dheadless.expectedFingerprint=000…0`, a
   verification-only override the normal gate never sets): process fails with
   `ARCH-024 headless fingerprint mismatch`. Detected.
2. Synthetic JAR containing an `org/lwjgl/FakeGraphicsEntry.class` entry added
   to the runtime classpath: process fails with
   `ARCH-024 graphics or research infrastructure present…`. Detected.

Recorded launcher output (final run): `raw/final/logs/headless-and-architectureCheck.log`.
Scope: graphics-free Core execution only — no renderer or GPU-driver claim. The
digest is a smoke aggregate, not a substitute for the 18/163 differential corpora.
