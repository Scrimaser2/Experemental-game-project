# Fresh GL runtime evidence

## First attempt (background battery) - environment failure, not a rendering result

`./gradlew :lwjgl3:glRuntimeQualification -PglQualificationOutput=<...>/09-gl-runtime.output --rerun-tasks --no-build-cache --console plain`
exited 1 before any frame was rendered:

```
java.lang.NullPointerException
  at org.lwjgl.glfw.GLFW.nglfwGetMonitorPos
  at com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration.toLwjgl3Monitor
  at com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application.createGlfwWindow
```

The process launched by the background driver could not obtain a GLFW monitor. Logs:
`raw/verification/battery-logs/09-gl-runtime.{stdout,stderr}.log`. No report was produced.

## Retry (foreground) - real GL context, exit 0

Same worktree, same revision `656605eee1a26a0291c446c86502ca2a6b1488c3`:

```
./gradlew :lwjgl3:glRuntimeQualification -PglQualificationOutput=<...>/09-gl-runtime-retry.output --no-daemon --console plain
cwd: /Users/redcollar/Desktop/rpg_dev/phase3b4a56-candidate
exit: 0
```

The harness ran the real LWJGL3/GLFW OpenGL context (Apple M1 Pro, `2.1 Metal - 90.5`), captured
all ten frames, reported `failed=false` and `glErrors=[]`, and wrote ten PNGs.

## Cross-revision verification with the new tool

```
python3 tools/rendering/verify_gl_qualification.py reference-report.json candidate-report.json \
  --mode full --reference-png-dir reference-png --candidate-png-dir candidate-png \
  --reference-revision a6c99d69a6514282d20eb84121b55a55864dba1c \
  --candidate-revision 656605eee1a26a0291c446c86502ca2a6b1488c3 \
  --receipt receipt.json --json-out result.json
exit: 0
```

`REPORT_VALID=PASS`, `IMAGE_BYTES_VERIFIED=PASS`, `PIXELS_EQUIVALENT=PASS`,
`LIFECYCLE_VERIFIED=PASS`; 9 deterministic captures compared, `09-world-time-seed` excluded, zero
differing pixels.

Inputs: the reference report/PNGs are the 5.5 GL pair (`phase3b4a55-work/runs/ref-gl-a`, inventoried
in the 5.5 `external-inventory.json`); the candidate report/PNGs are the retry above. PNG
directories are kept external (15 MB) and listed in `external-inventory.json`.
