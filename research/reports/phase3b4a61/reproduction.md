# Reproduction - Phase 3B.4a.6.1

All commands were run from `/Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/impl`
on branch `phase3b4a61-performance-baseline`
(`00271df00ace3074c6c4ee8021ebed44d3897aeb`). The owner tree was not used for
measurements.

## Toolchain and inputs

```
JAVA=/Users/redcollar/Library/Java/JavaVirtualMachines/corretto-23.0.2-1/Contents/Home/bin/java
export ANDROID_HOME=/Users/redcollar/Library/Android/sdk
./gradlew --version
```

`:core` research runtime classpath was exported with a local init script
(`/Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/print-classpath.gradle`) and
saved to `runs/research-classpath.txt`.

## Measurement plan and fork runs

```
# plan SHA-256 before the series
shasum -a 256 research/reports/phase3b4a61/measurement-plan.json

# one fork JVM at a time
/Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/run-local-L.sh 1
/Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/run-local-L.sh 2
/Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/run-local-L.sh 3
```

`run-local-L.sh` uses Corretto 23.0.2 aarch64,
`-Xms512m -Xmx2g -XX:+UseG1GC -XX:ActiveProcessorCount=6`, warm-ups=10,
stabilization=2000 ms, cases
`adaptive-routing,known-unsatisfied,lake-bearing-scoped-balance`,
`providerObservation=false`, FULL export budget 67108864, and 10 measured
samples.

## Analysis and controls

```
python3 research/reports/phase3b4a61/scripts/verify_local_series.py \
  --plan research/reports/phase3b4a61/measurement-plan.json \
  --runs-root /Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/runs/L-20261223 \
  --historical-field-hashes research/reports/phase3b4a41b3/results/phase3b4a41b3-results-20261210T120930Z/phase3b4a41b3-results/runs/preflight-C-r1-p1-20261210T120330Z/evidence/field-hashes.csv \
  --frozen-sha256 74406a0c34844a556a3d28fee4fa838a04b634ecb5297c545a7347b623da4bf8 \
  --json-out research/reports/phase3b4a61/raw/local-series-validation.json

python3 research/reports/phase3b4a61/scripts/independent_repeatability.py \
  /Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/runs/L-20261223 \
  fork1 fork2 fork3 \
  --json-out research/reports/phase3b4a61/raw/independent-repeatability.json

python3 research/reports/phase3b4a61/scripts/summarize_series.py
python3 research/reports/phase3b4a61/scripts/local_controls.py
```

`local_controls.py` uses disposable copies and leaves the original evidence
untouched. It writes `raw/controls-ledger.csv`.

## GL re-check (AUD-56-04)

```
python3 tools/rendering/verify_gl_qualification.py \
  research/reports/phase3b4a56/raw/gl-fresh/reference-report.json \
  research/reports/phase3b4a56/raw/gl-fresh/candidate-report.json \
  --mode full \
  --reference-png-dir /Users/redcollar/Desktop/rpg_dev/phase3b4a56-work/raw/gl-png/reference \
  --candidate-png-dir /Users/redcollar/Desktop/rpg_dev/phase3b4a56-work/raw/gl-png/candidate \
  --reference-revision a6c99d69a6514282d20eb84121b55a55864dba1c \
  --candidate-revision 656605eee1a26a0291c446c86502ca2a6b1488c3 \
  --json-out /Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/runs/aud56-04-recheck/result-recheck.json
```

## Regression suite

```
python3 -m unittest discover -s benchmarks/tests -v
python3 -m unittest discover -s tools/architecture/tests -v
python3 -m unittest discover -s tools/research/tests -v
python3 -m unittest discover -s tools/rendering/tests -v

./gradlew check --dry-run --console plain

./gradlew :core:detektMain :core:detektResearch :core:detekt :research:detekt \
  :rendering:detekt :lwjgl3:detekt :android:detekt \
  --rerun-tasks --no-build-cache --continue --console plain

./gradlew check --rerun-tasks --no-build-cache --continue --no-daemon \
  --console plain --info

./gradlew architectureCheck --rerun-tasks --no-build-cache --continue --no-daemon

./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test \
  :android:compileDebugKotlin :android:compileReleaseKotlin \
  --rerun-tasks --no-build-cache --continue
```

Logs and exit codes are kept in `runs/regression/`. The Gradle task attribution
ledger is generated from the `--info` log:

```
python3 research/reports/phase3b4a61/scripts/gradle_task_ledger.py \
  --graph runs/regression/02-check-dry-run.stdout.log \
  --execution runs/regression/11-check-info.stdout.log \
  --out research/reports/phase3b4a61/raw/task-attribution/check-task-ledger.csv
```

## Deliveries

```
python3 research/reports/phase3b4a61/scripts/build_manifest.py research/reports/phase3b4a61
python3 research/reports/phase3b4a61/scripts/build_raw_index.py \
  /Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/delivery-raw \
  --out research/reports/phase3b4a61/raw-index.json
python3 research/reports/phase3b4a61/scripts/package_delivery.py \
  --delivery-dir /Users/redcollar/Desktop/rpg_dev \
  --compact-root research/reports/phase3b4a61 \
  --raw-root /Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/delivery-raw \
  --standalone-root research/reports/phase3b4a61 \
  --prefix rpg-performance-phase3b4a61
```

The delivery receipt is written outside the archives. Archive SHA-256 and final
B20 confirmation live in that receipt.
