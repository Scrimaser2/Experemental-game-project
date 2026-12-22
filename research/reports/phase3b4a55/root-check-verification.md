# Root check verification

## Command and result

`./gradlew check --continue --no-daemon --console plain` on the exact implementation revision: **exit 0**, no failed task (`raw/logs/final-05-root-check.log`, 20642 bytes). The run executed the headless qualification, the architecture checks, the Android lint (debug HTML report written) and the aggregate checks; quiet logging means the log contains task output rather than a per-task list, and the exit code is the authoritative result.

Attempt history: a first root-check launch was terminated with SIGTERM (exit 143) when the execution server restarted; it produced no verdict and is retained as `raw/logs/final-05-root-check-attempt1-interrupted.log`. The successful rerun is the receipt above.

## Headless pin (ARCH-024)

The architecture gate log contains the actual emitted lines:

```
HEADLESS_PINNED_DEFAULT=seed=24301|size=175|status=PASS
HEADLESS_JAVA=21.0.6 vendor=Eclipse Adoptium
HEADLESS_RESULT=seed=24301|lakes=51|lake-owners=1229|nodes=12338|edges=11989|terminals=347|regions=484|partition=7ebc169c...|contract=1c6782d7...|region=0,0:PASS|region-cells=4096
HEADLESS_FINGERPRINT=7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1
```

Independently recomputed: `printf '%s' "<value after HEADLESS_RESULT=>" | shasum -a 256` = `7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1`, equal to the pin. The hash is over the value only, not the line prefix.

## Six negative controls (own execution results)

From the same log, each control runs the launcher in a separate JVM and must fail:

| Control | Logged result |
|---|---|
| deliberately wrong pinned fingerprint | `ARCH-024: wrong pinned fingerprint negative control detected.` |
| classpath polluted with a synthetic graphics JAR | `ARCH-024: forbidden graphics classpath-entry negative control detected.` |
| neutral-named Android archive | `ARCH-024: neutral-named Android archive negative control detected.` |
| neutral-named research archive | `ARCH-024: neutral-named research archive negative control detected.` |
| neutral-named test archive | `ARCH-024: neutral-named test archive negative control detected.` |
| unreadable archive | `ARCH-024: unreadable archive negative control detected.` |
| permitted neutral archive (positive control) | `ARCH-024: permitted neutral archive control accepted.` |

The headless core run is not GL runtime evidence.

## Interpretation

A green root check closes only this phase's root-gate question. It does not declare parent phase 5.6 complete, does not promote the parent 3B.4a.5 verdict and does not start performance work.
