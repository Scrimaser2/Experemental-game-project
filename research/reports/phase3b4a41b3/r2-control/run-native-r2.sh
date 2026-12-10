#!/usr/bin/env bash
set -euo pipefail
usage() { echo 'run-native.sh --phase prepare-jdk|host-preflight|repeatability|comparison|diagnostic|package-results [--round 1|2] [--results-dir PATH] [--platform linux/amd64] [--cpuset-cpus LIST] [--approval FILE] [--case CASE]' >&2; }
phase= results_root= platform= cpus= approval= case_name=adaptive-routing warmups=10 stabilization_millis=2000 repeatability_round=1
while (($#)); do
  case "$1" in
    --phase) (($# >= 2)) || { usage; exit 2; }; phase=$2; shift 2 ;;
    --round) (($# >= 2)) || { usage; exit 2; }; repeatability_round=$2; shift 2 ;;
    --results-dir) (($# >= 2)) || { usage; exit 2; }; results_root=$2; shift 2 ;;
    --platform) (($# >= 2)) || { usage; exit 2; }; platform=$2; shift 2 ;;
    --cpuset-cpus) (($# >= 2)) || { usage; exit 2; }; cpus=$2; shift 2 ;;
    --approval) (($# >= 2)) || { usage; exit 2; }; approval=$2; shift 2 ;;
    --case) (($# >= 2)) || { usage; exit 2; }; case_name=$2; shift 2 ;;
    --warmups) (($# >= 2)) || { usage; exit 2; }; warmups=$2; shift 2 ;;
    --stabilization-millis) (($# >= 2)) || { usage; exit 2; }; stabilization_millis=$2; shift 2 ;;
    *) usage; exit 2 ;;
  esac
done
case "$phase" in prepare-jdk|host-preflight|repeatability|comparison|diagnostic|package-results) ;; *) usage; exit 2 ;; esac
[[ $repeatability_round == 1 || $repeatability_round == 2 ]] || { usage; exit 2; }
[[ $phase == repeatability || $repeatability_round == 1 ]] || { echo '--round 2 is valid only for repeatability.' >&2; exit 2; }
SCRIPT_DIR=$(cd "$(dirname "$0")" && pwd -P)
RELEASE_DIR=${BENCHMARK_RELEASE_DIR:-$(cd "$SCRIPT_DIR/.." && pwd -P)}
RELEASE_DIR=$(cd "$RELEASE_DIR" && pwd -P)
release_id=$(basename "$RELEASE_DIR")
if [[ -z $results_root ]]; then results_root="$RELEASE_DIR/results"; fi
mkdir -p "$results_root"
results_root=$(cd "$results_root" && pwd -P)
if [[ $phase == package-results ]]; then "$SCRIPT_DIR/package-results.sh" "$results_root"; exit 0; fi
if [[ $phase == prepare-jdk ]]; then
  (cd "$RELEASE_DIR" && sha256sum --check manifest.sha256 && sha256sum --check payloads.sha256)
  jdk_archive=$(sed -n 's/.*"jdk_archive": "\([^"]*\)".*/\1/p' "$RELEASE_DIR/manifest.json")
  [[ $jdk_archive == runtime/amazon-corretto-23.0.2.7.1-linux-x64.tar.gz ]] || { echo 'Unexpected JDK archive path.' >&2; exit 1; }
  [[ ! -e $RELEASE_DIR/runtime/jdk ]] || { echo 'JDK destination already exists; preserving it.' >&2; exit 1; }
  mkdir "$RELEASE_DIR/runtime/jdk"
  tar -xzf "$RELEASE_DIR/$jdk_archive" --strip-components=1 -C "$RELEASE_DIR/runtime/jdk"
  "$RELEASE_DIR/runtime/jdk/bin/java" -version 2>&1 | tee "$results_root/bundled-jdk-version.txt"
  grep -q '23.0.2' "$results_root/bundled-jdk-version.txt" && grep -q 'Corretto' "$results_root/bundled-jdk-version.txt" || { echo 'Bundled JDK identity mismatch.' >&2; exit 1; }
  printf 'Prepared target-native JDK at %s/runtime/jdk\n' "$RELEASE_DIR"
  exit 0
fi
[[ $platform == linux/amd64 && $(uname -s):$(uname -m) == Linux:x86_64 ]] || { echo 'Release requires native Linux x86_64.' >&2; exit 1; }
export JAVA_HOME="$RELEASE_DIR/runtime/jdk" PATH="$RELEASE_DIR/runtime/jdk/bin:$PATH"
[[ -x $JAVA_HOME/bin/java && -x $JAVA_HOME/bin/jfr ]] || { echo 'Run --phase prepare-jdk first.' >&2; exit 1; }
manifest="$RELEASE_DIR/manifest.json"
(cd "$RELEASE_DIR" && sha256sum --check manifest.sha256 && sha256sum --check payloads.sha256)
grep -q '"execution_mode": "direct-jvm"' "$manifest" || { echo 'Not a direct-JVM release.' >&2; exit 1; }
grep -q '"research_export_mode": "FULL"' "$manifest" || { echo 'Release does not require full raw evidence export.' >&2; exit 1; }
grep -q '"research_export_budget_bytes": 67108864' "$manifest" || { echo 'Release full-evidence budget differs from the frozen 64 MiB policy.' >&2; exit 1; }
export_budget_bytes=67108864
if [[ $phase == host-preflight ]]; then
  stamp=$(date -u +%Y%m%dT%H%M%SZ)
  "$SCRIPT_DIR/host-preflight.sh" --output "$results_root/host-preflight-$stamp.txt" --observe-seconds 60
  echo 'Host snapshot recorded; transfer it locally for review.'
  exit 0
fi
[[ $warmups =~ ^[0-9]+$ && $warmups -le 200 && $stabilization_millis =~ ^[0-9]+$ && $stabilization_millis -le 60000 ]] || { echo 'Warmups 0..200; stabilization 0..60000 ms.' >&2; exit 2; }
[[ -n $cpus && $cpus =~ ^[0-9,-]+$ ]] || { echo 'Pass six permitted guest CPU IDs using --cpuset-cpus.' >&2; exit 2; }
cpu_count=0; selected=' '
for part in $(echo "$cpus" | tr ',' ' '); do
  if [[ $part == *-* ]]; then first=${part%-*}; last=${part#*-}; else first=$part; last=$part; fi
  [[ $first =~ ^[0-9]+$ && $last =~ ^[0-9]+$ && $last -ge $first ]] || { echo 'Invalid CPU list.' >&2; exit 2; }
  for ((cpu=first; cpu<=last; cpu++)); do
    case "$selected" in *" $cpu "*) echo 'Duplicate CPU id.' >&2; exit 2 ;; esac
    selected+="$cpu "; cpu_count=$((cpu_count+1))
  done
done
[[ $cpu_count -eq 6 ]] || { echo "Exactly six benchmark CPUs are required; got $cpu_count." >&2; exit 2; }
allowed=$(awk '/^Cpus_allowed_list:/ {print $2}' /proc/self/status)
taskset -pc $$ >/dev/null
allowed_ids=' '
for part in $(echo "$allowed" | tr ',' ' '); do
  if [[ $part == *-* ]]; then first=${part%-*}; last=${part#*-}; else first=$part; last=$part; fi
  for ((cpu=first; cpu<=last; cpu++)); do allowed_ids+="$cpu "; done
done
for part in $(echo "$cpus" | tr ',' ' '); do
  if [[ $part == *-* ]]; then first=${part%-*}; last=${part#*-}; else first=$part; last=$part; fi
  for ((cpu=first; cpu<=last; cpu++)); do case "$allowed_ids" in *" $cpu "*) ;; *) echo "CPU $cpu outside host affinity $allowed." >&2; exit 1 ;; esac; done
done
printf 'direct_jvm=true; root_uid=%s; allowed_cpus=%s; benchmark_cpus=%s; memory_limit=none; network_isolation=none\n' "$(id -u)" "$allowed" "$cpus"
[[ $(java -version 2>&1) == *'23.0.2'* ]] || { echo 'Unexpected Java version.' >&2; exit 1; }
exec 9>"$results_root/.benchmark.lock"
flock -n 9 || { echo 'Another benchmark owns this results directory.' >&2; exit 1; }
get_state() { awk -F= -v key="$1" '$1==key {print substr($0,index($0,"=")+1); found=1} END{if(!found) exit 1}' "$results_root/budget-state.properties" 2>/dev/null || echo "${2:-0}"; }
set_state() { local key=$1 value=$2 temp="$results_root/budget-state.properties.partial.$$"; if [[ -f $results_root/budget-state.properties ]]; then awk -F= -v key="$key" '$1!=key {print}' "$results_root/budget-state.properties" > "$temp"; else : > "$temp"; fi; printf '%s=%s\n' "$key" "$value" >> "$temp"; mv "$temp" "$results_root/budget-state.properties"; }
sha256() { sha256sum "$1" | awk '{print $1}'; }
if [[ $phase == repeatability ]]; then
  host_approval="$results_root/host-qualification-approval.txt"
  [[ -r $host_approval && $(grep -Fx 'host_qualification=PASS' "$host_approval" || true) ]] || { echo 'Host PASS approval required by SFTP.' >&2; exit 1; }
  grep -Fxq "platform=$platform" "$host_approval" && grep -Fxq "release_id=$release_id" "$host_approval" || { echo 'Host approval does not match release/platform.' >&2; exit 1; }
  host_hash=$(sed -n 's/^host_report_sha256=//p' "$host_approval"); host_found=false
  for report in "$results_root"/host-preflight-*.txt; do [[ -f $report && $(sha256 "$report") == "$host_hash" ]] && host_found=true; done
  [[ $host_found == true ]] || { echo 'Approved host report checksum is missing or changed.' >&2; exit 1; }
fi
if [[ $phase == repeatability && $repeatability_round == 2 ]]; then
  approval=${approval:-$results_root/repeatability-adjustment-approval.txt}
else
  approval=${approval:-$results_root/comparison-qualification-approval.txt}
fi
has_approval() { grep -Fxq "$1" "$approval" 2>/dev/null; }
if [[ $phase == repeatability && $repeatability_round == 2 ]]; then
  [[ -r $approval && -r $results_root/repeatability-adjustment-note.md && -r $results_root/repeatability-adjustment-analysis.json ]] || { echo 'Round-2 approval, analysis, and note must be transferred by SFTP.' >&2; exit 1; }
  harness=$(sed -n 's/^harness_sha256=//p' "$RELEASE_DIR/revisions/C/revision.properties")
  has_approval 'repeatability_adjustment=APPROVED' && has_approval "release_id=$release_id" && has_approval "platform=$platform" && has_approval "harness_sha256=$harness" || { echo 'Repeatability adjustment approval identity mismatch.' >&2; exit 1; }
  [[ $(sed -n 's/^warmups=//p' "$approval") == "$warmups" && $(sed -n 's/^stabilization_millis=//p' "$approval") == "$stabilization_millis" ]] || { echo 'Round-2 warm-up differs from approved policy.' >&2; exit 1; }
  [[ $(sha256 "$results_root/repeatability-adjustment-note.md") == "$(sed -n 's/^note_sha256=//p' "$approval")" ]] || { echo 'Adjustment note checksum mismatch.' >&2; exit 1; }
  [[ $(sha256 "$results_root/repeatability-adjustment-analysis.json") == "$(sed -n 's/^analysis_sha256=//p' "$approval")" ]] || { echo 'Round-1 analysis checksum mismatch.' >&2; exit 1; }
  [[ $(get_state preflight_successes 0) -ge 3 ]] || { echo 'Round 1 must retain three successful C-only JVMs.' >&2; exit 1; }
  for index in 1 2 3; do [[ $(get_state preflight_round1_process$index missing) == PASS ]] || { echo 'Round-1 process state is incomplete.' >&2; exit 1; }; done
fi
if [[ $phase == comparison ]]; then
  [[ -r $approval ]] && has_approval 'comparison_qualification=PASS' || { echo 'Local repeatability approval required via SFTP.' >&2; exit 1; }
  has_approval "release_id=$release_id" && has_approval "platform=$platform" || { echo 'Comparison approval references a different release/platform.' >&2; exit 1; }
  harness=$(sed -n 's/^harness_sha256=//p' "$RELEASE_DIR/revisions/C/revision.properties")
  has_approval "harness_sha256=$harness" && [[ $(sed -n 's/^warmups=//p' "$approval") == "$warmups" ]] && [[ $(sed -n 's/^stabilization_millis=//p' "$approval") == "$stabilization_millis" ]] || { echo 'Approved harness/warm-up differs.' >&2; exit 1; }
fi
if [[ $phase == diagnostic ]]; then case "$case_name" in adaptive-routing|known-unsatisfied|lake-bearing-scoped-balance|qualified-lake-free|spatial-transit) ;; *) echo 'Unknown diagnostic case.' >&2; exit 2 ;; esac; fi
preflight=$(get_state preflight_successes 0); comparisons=$(get_state comparison_successes 0)
diagnostics=$(get_state diagnostic_successes 0); invalid=$(get_state invalid_attempts 0)
process_minutes=$(get_state benchmark_process_minutes 0)
run_one() {
  local role=$1 run_id=$2 cases=$3 isolated=$4 jfr=$5 samples=$6 run_warmups=$7 block=${8:-}
  local run_dir="$results_root/runs/$run_id" expected revision_file runtime classpath entry
  local started start_s ended end_s elapsed rc telemetry_rc status limit launcher telemetry_pid harness
  case "$role" in
    A) expected=1cda2f3f971046b155b29a137e386b7f55fd5db5 ;;
    B) expected=225387939ac40d6a95321e5d8b4088a786a26f89 ;;
    C) expected=08661c4dc1f9e730826fab9a6a65d7560fe43e43 ;;
  esac
  revision_file="$RELEASE_DIR/revisions/$role/revision.properties"
  grep -Fxq "revision=$expected" "$revision_file" || { echo "Revision identity mismatch for $role." >&2; return 1; }
  runtime="$RELEASE_DIR/revisions/$role/runtime"; classpath=
  while IFS= read -r entry; do [[ -n $entry ]] || continue; [[ -z $classpath ]] || classpath+=:; classpath+="$runtime/$entry"; done < <(tr ':' '\n' < "$runtime/classpath.txt")
  [[ ! -e $run_dir ]] || { echo "Preserving existing run directory $run_dir" >&2; return 2; }
  mkdir -p "$run_dir/evidence"
  started=$(date -u +%Y-%m-%dT%H:%M:%SZ); start_s=$(date +%s)
  limit=$(awk -v m="$process_minutes" 'BEGIN{n=int((120-m)*60)-5; if(n<1)n=1; print n}')
  harness=$(sed -n 's/^harness_sha256=//p' "$revision_file")
  common=(-Xms512m -Xmx2g -XX:+UseG1GC -XX:ActiveProcessorCount=6
    "-Dterrain.benchmark.revision=$expected" "-Dterrain.benchmark.harnessSha256=$harness"
    "-Dterrain.benchmark.warmups=$run_warmups" -Dterrain.benchmark.captureStages=true
    "-Dterrain.benchmark.cases=$cases" "-Dterrain.benchmark.stabilizationMillis=$stabilization_millis"
    "-Dterrain.benchmark.isolated=$isolated" -Dterrain.benchmark.providerObservation=false
    -Dterrain.research.export=FULL "-Dterrain.research.fullBudgetBytes=$export_budget_bytes")
  if [[ $jfr == true ]]; then
    timeout --signal=INT --kill-after=5 "$limit" taskset -c "$cpus" "$JAVA_HOME/bin/java" "${common[@]}" \
      "-XX:StartFlightRecording=filename=$run_dir/diagnostic.jfr,settings=profile,dumponexit=true" \
      "-Xlog:gc*,jit+compilation=info:file=$run_dir/jvm-gc-jit.log:time,uptime,level,tags" \
      -cp "$classpath" com.dungeonMaster.terrainresearch.Phase3A4bRuntimeBenchmark "$run_dir/evidence" "$samples" > "$run_dir/java.log" 2>&1 &
  else
    timeout --signal=INT --kill-after=5 "$limit" taskset -c "$cpus" "$JAVA_HOME/bin/java" "${common[@]}" \
      "-Xlog:gc*,jit+compilation=info:file=$run_dir/jvm-gc-jit.log:time,uptime,level,tags" \
      -cp "$classpath" com.dungeonMaster.terrainresearch.Phase3A4bRuntimeBenchmark "$run_dir/evidence" "$samples" > "$run_dir/java.log" 2>&1 &
  fi
  launcher=$!
  printf '%s\n' "$launcher" > "$run_dir/benchmark.pid"
  "$SCRIPT_DIR/collect-telemetry.sh" "$run_dir/linux-telemetry.csv" "$run_dir/benchmark.pid" 1 > "$run_dir/telemetry.log" 2>&1 & telemetry_pid=$!
  set +e
  wait "$launcher"; rc=$?
  wait "$telemetry_pid"; telemetry_rc=$?
  set -e
  end_s=$(date +%s); ended=$(date -u +%Y-%m-%dT%H:%M:%SZ); elapsed=$((end_s-start_s))
  process_minutes=$(awk -v m="$process_minutes" -v s="$elapsed" 'BEGIN{printf "%.6f",m+s/60}')
  set_state benchmark_process_minutes "$process_minutes"
  status=PASS
  [[ $rc -eq 0 && $telemetry_rc -eq 0 ]] || status=FAILED
  for entry in runtime-environment.properties runtime-evidence.csv.gz field-hashes.csv protocol-stages.csv regional-generation-invocations.csv benchmark-summary.csv research-export-summary.json; do [[ -s $run_dir/evidence/$entry ]] || status=FAILED; done
  if [[ $cases == all ]]; then selected_case_count=5; else selected_case_count=$(awk -F, '{print NF}' <<< "$cases"); fi
  expected_export_rows=$((selected_case_count * 2 * samples))
  export_summary="$run_dir/evidence/research-export-summary.json"
  if [[ -s $export_summary ]]; then
    grep -Fq '"mode":"FULL"' "$export_summary" || status=FAILED
    grep -Fq '"exportComplete":true' "$export_summary" || status=FAILED
    grep -Fq '"recordsTruncated":0' "$export_summary" || status=FAILED
    grep -Fq "\"measurementsEvaluated\":$expected_export_rows" "$export_summary" || status=FAILED
    grep -Fq "\"recordsPersisted\":$expected_export_rows" "$export_summary" || status=FAILED
  fi
  [[ $jfr != true || -s $run_dir/diagnostic.jfr ]] || status=FAILED
  cp "$run_dir/evidence/"* "$run_dir/" 2>/dev/null || true
  printf '{\n "run_id":"%s","phase":"%s","revision_role":"%s","revision":"%s","status":"%s",\n "started_utc":"%s","ended_utc":"%s","exit_code":%d,"platform":"%s","execution_mode":"direct-jvm",\n "release_id":"%s","harness_sha256":"%s",\n "resource_limits":{"cpuset_cpus":"%s","memory_limit_bytes":null,"network_isolation":"none","cpu_bandwidth_quota":"inherited host cgroup only","container":false,"uid":%d},\n "protocol":{"cases":"%s","isolated":%s,"provider_observation":false,"samples_per_case_mode":%d,"warmups":%d,"stabilization_millis":%d,"jfr":%s,"block_id":"%s","elapsed_seconds_upper_bound":%d},\n "research_export":{"mode":"FULL","budget_bytes":%d,"requested_rows":%d},\n "telemetry_exit_code":%d\n}\n' \
    "$run_id" "$phase" "$role" "$expected" "$status" "$started" "$ended" "$rc" "$platform" "$release_id" "$harness" "$cpus" "$(id -u)" "$cases" "$isolated" "$samples" "$run_warmups" "$stabilization_millis" "$jfr" "$block" "$elapsed" "$export_budget_bytes" "$expected_export_rows" "$telemetry_rc" > "$run_dir/run-manifest.json"
  if [[ $status == PASS ]]; then
    case "$phase" in
      repeatability) preflight=$((preflight+1)); set_state preflight_successes "$preflight" ;;
      comparison) comparisons=$((comparisons+1)); set_state comparison_successes "$comparisons" ;;
      diagnostic) diagnostics=$((diagnostics+1)); set_state diagnostic_successes "$diagnostics" ;;
    esac
    [[ -z $block ]] || set_state "comparison_${block}_${role}" PASS
    printf 'Completed %s (%s) in %s seconds.\n' "$run_id" "$role" "$elapsed"
  else
    invalid=$((invalid+1)); set_state invalid_attempts "$invalid"
    printf 'Retained failed run %s, java exit=%s telemetry exit=%s.\n' "$run_id" "$rc" "$telemetry_rc" >&2
    return 1
  fi
}
run_checked() {
  local role=$1 run_id=$2 cases=$3 isolated=$4 jfr=$5 samples=$6 run_warmups=$7 block=${8:-}
  [[ $invalid -lt 3 && $(awk -v m="$process_minutes" 'BEGIN{print (m<120)?"yes":"no"}') == yes ]] || { echo 'Finite invalid-attempt or process-minute budget reached.' >&2; return 1; }
  case "$phase" in
    repeatability) [[ $preflight -lt 6 ]] || { echo 'C-only success ceiling reached.' >&2; return 1; } ;;
    comparison) [[ $comparisons -lt 18 ]] || { echo 'Comparison success ceiling reached.' >&2; return 1; } ;;
    diagnostic) [[ $diagnostics -lt 4 ]] || { echo 'Diagnostic success ceiling reached.' >&2; return 1; } ;;
  esac
  run_one "$role" "$run_id" "$cases" "$isolated" "$jfr" "$samples" "$run_warmups" "$block"
}
stamp=$(date -u +%Y%m%dT%H%M%SZ)
case "$phase" in
  repeatability)
    for index in 1 2 3; do
      state_key="preflight_round${repeatability_round}_process${index}"
      [[ $(get_state "$state_key" missing) == PASS ]] && continue
      run_id="preflight-C-r${repeatability_round}-p$index-$stamp"
      run_checked C "$run_id" adaptive-routing,known-unsatisfied,lake-bearing-scoped-balance false false 10 "$warmups"
      set_state "$state_key" PASS
    done ;;
  comparison)
    for order in ABC BCA CAB ACB CBA BAC; do
      for role in $(echo "$order" | fold -w1); do
        [[ $(get_state "comparison_${order}_${role}" missing) == PASS ]] && continue
        run_id="comparison-$order-$role-$stamp"
        run_checked "$role" "$run_id" all false false 10 "$warmups" "$order"
      done
    done ;;
  diagnostic)
    for index in 1 2 3 4; do
      if ((index % 2)); then isolated=true; cases=$case_name; else isolated=false; cases=adaptive-routing,known-unsatisfied,lake-bearing-scoped-balance; fi
      run_id="diagnostic-C-$case_name-$index-$stamp"
      run_checked C "$run_id" "$cases" "$isolated" true 10 "$warmups"
    done ;;
esac
