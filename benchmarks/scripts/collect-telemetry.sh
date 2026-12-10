#!/usr/bin/env bash
set -euo pipefail

if [[ $# -lt 2 || $# -gt 3 ]]; then
  echo "usage: collect-telemetry.sh OUTPUT_CSV PID_FILE [INTERVAL_SECONDS]" >&2
  exit 2
fi

output=$1
pid_file=$2
interval=${3:-1}
mkdir -p "$(dirname "$output")"
if [[ ! -e $output ]]; then
  printf 'timestamp_epoch_ms,stage,source,key,value\n' > "$output"
fi

timestamp_ms() { date +%s%3N 2>/dev/null || date +%s000; }
record() {
  local stage=$1 source=$2 key=$3 value=$4
  value=${value//$'\n'/;}
  value=${value//,/;}
  printf '%s,%s,%s,%s,%s\n' "$(timestamp_ms)" "$stage" "$source" "$key" "${value:-NA}" >> "$output"
}
read_file() {
  local stage=$1 source=$2 path=$3 key=${4:-value}
  if [[ -r $path ]]; then
    while IFS= read -r line; do record "$stage" "$source" "$key" "$line"; done < "$path"
  else
    record "$stage" "$source" "$key" "UNAVAILABLE"
  fi
}
sample() {
  local stage=$1 path value key
  value=$(awk '$1 == "cpu" { for (i=2; i<=NF; i++) total += $i; steal=$9 } END { if (NR) printf "total_ticks=%d;steal_ticks=%d", total, steal }' /proc/stat 2>/dev/null || true)
  record "$stage" proc/stat aggregate "${value:-UNAVAILABLE}"
  value=$(awk '/^MemAvailable:/ { print $2 " kB" }' /proc/meminfo 2>/dev/null || true)
  record "$stage" proc/meminfo MemAvailable "${value:-UNAVAILABLE}"
  for path in /proc/pressure/cpu /proc/pressure/memory; do
    read_file "$stage" proc/pressure "$path" "$(basename "$path")"
  done

  local cgroup=/sys/fs/cgroup
  if [[ -r /proc/self/cgroup ]]; then
    local relative
    relative=$(awk -F: '$1 == "0" && $2 == "" { print $3; exit }' /proc/self/cgroup)
    if [[ -n $relative && -d "/sys/fs/cgroup$relative" ]]; then cgroup="/sys/fs/cgroup$relative"; fi
  fi
  for file in cpu.stat cpu.max cpu.pressure cpuset.cpus.effective memory.current memory.max memory.events memory.pressure memory.swap.current memory.swap.max; do
    path="$cgroup/$file"
    key=${file//./_}
    if [[ -r $path ]]; then
      while IFS= read -r line; do record "$stage" cgroup "$key" "$line"; done < "$path"
    else
      record "$stage" cgroup "$key" "UNAVAILABLE"
    fi
  done

  if [[ -r /proc/self/cgroup && ! -r $cgroup/cpu.max ]]; then
    local controller relative_v1 mount_v1 current_v1 file_v1
    for controller in cpu cpuset memory; do
      relative_v1=$(awk -F: -v c="$controller" '$2 ~ ("(^|,)" c "(,|$)") { print $3; exit }' /proc/self/cgroup)
      mount_v1=$(awk -v c="$controller" '$0 ~ / - cgroup / { split($0, sides, " - "); split(sides[1], fields, " "); if (sides[2] ~ ("(^|,)" c "(,|$)")) { print fields[5]; exit } }' /proc/self/mountinfo)
      [[ -n $mount_v1 ]] || { record "$stage" cgroup-v1 "$controller" "UNAVAILABLE"; continue; }
      current_v1="$mount_v1${relative_v1:-}"
      [[ -d $current_v1 ]] || current_v1=$mount_v1
      case "$controller" in
        cpu) files_v1='cpu.stat cpu.cfs_quota_us cpu.cfs_period_us' ;;
        cpuset) files_v1='cpuset.cpus' ;;
        memory) files_v1='memory.usage_in_bytes memory.limit_in_bytes memory.failcnt memory.memsw.usage_in_bytes memory.memsw.limit_in_bytes' ;;
      esac
      for file_v1 in $files_v1; do
        if [[ -r $current_v1/$file_v1 ]]; then
          while IFS= read -r line; do record "$stage" cgroup-v1 "$file_v1" "$line"; done < "$current_v1/$file_v1"
        else
          record "$stage" cgroup-v1 "$file_v1" "UNAVAILABLE"
        fi
      done
    done
    record "$stage" cgroup-v1 memory.pressure UNAVAILABLE
  fi
}

sample before benchmark JVM
for _ in $(seq 1 50); do
  [[ -f $pid_file ]] && break
  sleep 0.1
done
if [[ ! -f $pid_file ]]; then
  record error collector benchmark_pid "pid file was not published within five seconds"
  exit 1
fi
pid=$(cat "$pid_file")
record during collector benchmark_pid "$pid"
while kill -0 "$pid" 2>/dev/null; do
  sleep "$interval"
  sample during benchmark JVM
done
sample after benchmark JVM
