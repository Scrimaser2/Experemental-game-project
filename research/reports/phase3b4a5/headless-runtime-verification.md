# Headless runtime verification (ARCH-024)

## Command

```bash
./gradlew :core:headlessRuntimeQualification
```

The Gradle `JavaExec` task launches a separate JVM:

```text
main class: com.dungeonMaster.headless.HeadlessRuntimeQualification
classpath: core/src/headlessTest runtime (verification-only source set)
working dir: repository root
exit status: 0
```

## Toolchain

| Item | Value |
|---|---|
| JVM vendor | Eclipse Adoptium |
| JVM version | 21.0.6 |
| Java executable | Gradle-provisioned Adoptium JDK 21 |
| Source revision | `1bcf1398add879d5164b49284aa1b6e21ba517f0` (working tree) |

## Runtime classpath (complete, shortened to artifact names)

`core/build/classes/{java,kotlin,resources}/headlessTest`, `core/build/classes/java/main`,
`core/build/classes/kotlin/main`, `core/build/resources/main`, `kotlin-stdlib-2.3.21`,
`squidgrid-4.0.11`, `annotations-13.0`, `squidcore-4.0.11`, `crux-0.1.3`, `digital-0.10.0`,
`jdkgdxds-2.1.3`, `regexodus-0.1.21`, `juniper-0.10.3`, `funderby-0.1.2`, `lombok-1.18.44`.

No LibGDX, LWJGL, Android, rendering, lwjgl3 or research artifact is present. `jdkgdxds` is a
primitive-collections library, not LibGDX. The launcher itself re-checks the classpath and fails
the process if a graphics or research artifact appears.

## Executed production functionality

- `WorldModelGenerator(175).generate(WorldSeed(24301), HydrologyConfig())`
- `ConservativeHydrologyResolver.resolveTerrain`
- `EffectiveHydrologyGraphBuilder.fromConservative`
- `ConservativeRegionPartitioner.physicalInventory` and `partition` (16 000 m regions)
- `RegionalPartitionResult.contract` materialization
- `RegionalTerrainGenerator.generate` for region `0,0` (250 m L1)

No LibGDX, LWJGL, Android or graphics context was initialized. The result does not rely on
`java.awt.headless`.

## Deterministic result

```text
HEADLESS_RESULT=seed=24301|lakes=51|lake-owners=1229|nodes=12338|edges=11989|terminals=347|regions=484|partition=7ebc169c0f5eca7c5762d5b1759cfcf855c12efc29dbfc87efec72c98cad4e46|contract=1c6782d77ed976c3fc71e80fd76fdc205db73d39c78764ef5a7c3fc35a7faf4e|region=0,0:PASS|region-cells=4096
HEADLESS_FINGERPRINT=7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1
```

## Verified task wiring

`:core:headlessRuntimeQualification` is a dependency of `:core:check`, so root
`./gradlew check` executes the headless process rather than a printed status summary.

## Limitation

This proves graphics-free execution of core production generation. It does not prove renderer or
GPU-driver behavior, which remains covered separately by fake-device policy tests and the renderer
architecture gate.
