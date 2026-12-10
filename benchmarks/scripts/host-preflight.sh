#!/usr/bin/env bash
set -euo pipefail

usage() { echo "usage: host-preflight.sh --output FILE [--observe-seconds 60]" >&2; }
out=
observe_seconds=60
while (($#)); do
  case "$1" in
    --output) (($# >= 2)) || { usage; exit 2; }; out=$2; shift 2 ;;
    --observe-seconds) (($# >= 2)) || { usage; exit 2; }; observe_seconds=$2; shift 2 ;;
    *) usage; exit 2 ;;
  esac
done
[[ -n $out && $observe_seconds =~ ^[0-9]+$ && $observe_seconds -ge 10 && $observe_seconds -le 300 ]] || {
  usage; echo "observation interval must be between 10 and 300 seconds" >&2; exit 2;
}
mkdir -p "$(dirname "$out")"
exec > "$out" 2>&1

section() { printf '\n## %s\n' "$1"; }
run_readonly() {
  local label=$1; shift
  printf '\n$ %s\n' "$label"
  if command -v "$1" >/dev/null 2>&1; then "$@" 2>&1 || printf '[unavailable: exit %s]\n' "$?"; else printf '[unavailable: command not installed]\n'; fi
}
file_or_unavailable() {
  local path=$1
  printf '\n### %s\n' "$path"
  if [[ -r $path ]]; then cat "$path"; else printf '[unavailable]\n'; fi
}
cpu_totals() {
  awk '$1 == "cpu" { total=0; for (i=2; i<=NF; i++) total += $i; printf "%d %d\n", total, $9 }' /proc/stat 2>/dev/null || echo 'NA NA'
}

printf 'phase=phase3b4a41b3-host-preflight\nstarted_utc=%s\nobservation_seconds=%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$observe_seconds"
section 'OS, kernel and virtualization'
run_readonly 'uname -a' uname -a
if [[ -r /etc/os-release ]]; then cat /etc/os-release; else printf 'os_release=UNAVAILABLE\n'; fi
run_readonly 'systemd-detect-virt' systemd-detect-virt
printf 'architecture=%s\n' "$(uname -m 2>/dev/null || echo UNAVAILABLE)"
run_readonly 'lscpu' lscpu
if [[ -r /sys/hypervisor/type ]]; then printf 'hypervisor_type='; cat /sys/hypervisor/type; else printf 'hypervisor_type=UNAVAILABLE\n'; fi

section 'CPU topology and effective affinity'
printf 'logical_cpu_count=%s\n' "$(getconf _NPROCESSORS_ONLN 2>/dev/null || echo UNAVAILABLE)"
awk '/^processor[[:space:]]*:|^model name[[:space:]]*:|^physical id[[:space:]]*:|^core id[[:space:]]*:|^siblings[[:space:]]*:|^cpu cores[[:space:]]*:/ { print }' /proc/cpuinfo 2>/dev/null || printf '[unavailable]\n'
grep -E '^(Cpus_allowed|Mems_allowed)' /proc/self/status 2>/dev/null || printf 'effective_affinity=UNAVAILABLE\n'
run_readonly 'taskset -pc $$' taskset -pc "$$"
topology_count=0
for path in /sys/devices/system/cpu/cpu[0-9]*/topology/thread_siblings_list; do
  [[ -r $path ]] || continue
  topology_count=$((topology_count + 1))
  printf '%s=' "$path"; cat "$path"
done
[[ $topology_count -gt 0 ]] || printf 'smt_topology=UNAVAILABLE\n'
frequency_count=0
for path in /sys/devices/system/cpu/cpu[0-9]*/cpufreq/scaling_cur_freq; do
  [[ -r $path ]] || continue
  frequency_count=$((frequency_count + 1))
  printf 'cpu_frequency_khz %s=' "${path%/cpufreq/scaling_cur_freq}"; cat "$path"
done
[[ $frequency_count -gt 0 ]] || printf 'cpu_frequency_observations=UNAVAILABLE\n'

section 'CPU cgroup limits and inherited hierarchy'
printf 'cgroup_filesystem=%s\n' "$(stat -fc %T /sys/fs/cgroup 2>/dev/null || echo UNAVAILABLE)"
cat /proc/self/cgroup 2>/dev/null || printf '[proc/self/cgroup unavailable]\n'
mount_point=/sys/fs/cgroup
relative=$(awk -F: '$1 == "0" && $2 == "" { print $3; exit }' /proc/self/cgroup 2>/dev/null || true)
current="$mount_point${relative:-}"
[[ -d $current ]] || current=$mount_point
while [[ -n $current && $current != / && $current != . ]]; do
  printf '\n[cgroup=%s]\n' "$current"
  for file in cpu.max cpuset.cpus.effective cpu.stat cpu.pressure; do
    if [[ -r $current/$file ]]; then printf '%s=' "$file"; tr '\n' ';' < "$current/$file"; printf '\n'; fi
  done
  parent=$(dirname "$current")
  [[ $parent == "$current" ]] && break
  current=$parent
done
printf '\n[cgroup-v1 mounts]\n'
awk '$0 ~ / - cgroup / {print}' /proc/self/mountinfo 2>/dev/null || printf '[unavailable]\n'
while IFS='|' read -r controllers relative_v1; do
  [[ -n $controllers ]] || continue
  for mount in $(awk -v c="$controllers" '$0 ~ / - cgroup / && index($0, c) {print $5}' /proc/self/mountinfo 2>/dev/null); do
    current_v1="$mount$relative_v1"
    [[ -d $current_v1 ]] || current_v1=$mount
    while [[ -n $current_v1 && $current_v1 != / && $current_v1 != . ]]; do
      printf '\n[cgroup-v1=%s controllers=%s]\n' "$current_v1" "$controllers"
      for file in cpuset.cpus cpu.cfs_quota_us cpu.cfs_period_us cpu.stat \
        memory.limit_in_bytes memory.usage_in_bytes memory.memsw.limit_in_bytes memory.failcnt; do
        if [[ -r $current_v1/$file ]]; then printf '%s=' "$file"; tr '\n' ';' < "$current_v1/$file"; printf '\n'; fi
      done
      parent_v1=$(dirname "$current_v1")
      [[ $parent_v1 == "$current_v1" ]] && break
      current_v1=$parent_v1
    done
  done
done < <(awk -F: '$2 ~ /(cpu|cpuset|memory)/ { print $2 "|" $3 }' /proc/self/cgroup 2>/dev/null)

section 'Memory, swap and storage'
awk '/^(MemTotal|MemAvailable|MemFree|SwapTotal|SwapFree):/ {print}' /proc/meminfo 2>/dev/null || printf '[unavailable]\n'
run_readonly 'free -b' free -b
run_readonly 'swapon --show' swapon --show
cat /proc/swaps 2>/dev/null || printf '[swap table unavailable]\n'
run_readonly 'lsblk -o NAME,TYPE,SIZE,ROTA,FSTYPE,MOUNTPOINTS' lsblk -o NAME,TYPE,SIZE,ROTA,FSTYPE,MOUNTPOINTS
run_readonly 'df -hT $HOME' df -hT "${HOME:-/}"

section 'Direct JVM runtime and cgroup configuration'
run_readonly 'java -version' java -version
run_readonly 'javac -version' javac -version
printf 'direct_execution=java process; no container limits or network namespace are applied\n'
printf 'execution_uid=%s\n' "$(id -u 2>/dev/null || echo UNAVAILABLE)"

section 'Existing workloads (observation only)'
run_readonly 'ps -eo pid,ppid,stat,pcpu,pmem,comm --sort=-pcpu | head -n 31' bash -c 'ps -eo pid,ppid,stat,pcpu,pmem,comm --sort=-pcpu | head -n 31'

section 'Idle CPU, steal and pressure observation'
run_readonly 'mpstat -P ALL 1 5' mpstat -P ALL 1 5
run_readonly 'vmstat 1 5' vmstat 1 5
file_or_unavailable /proc/pressure/cpu
file_or_unavailable /proc/pressure/memory
read -r before_total before_steal < <(cpu_totals)
printf 'baseline_proc_stat_total_ticks=%s\nbaseline_proc_stat_steal_ticks=%s\nbaseline_timestamp_utc=%s\n' "$before_total" "$before_steal" "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
sleep "$observe_seconds"
read -r after_total after_steal < <(cpu_totals)
printf 'final_proc_stat_total_ticks=%s\nfinal_proc_stat_steal_ticks=%s\nfinal_timestamp_utc=%s\n' "$after_total" "$after_steal" "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
if [[ $before_total =~ ^[0-9]+$ && $after_total =~ ^[0-9]+$ && $before_steal =~ ^[0-9]+$ && $after_steal =~ ^[0-9]+$ && $after_total -gt $before_total ]]; then
  awk -v t0="$before_total" -v t1="$after_total" -v s0="$before_steal" -v s1="$after_steal" \
    'BEGIN { printf "steal_tick_delta=%d\ntotal_tick_delta=%d\nsteal_percent_of_observed_cpu_time=%.6f\n", s1-s0, t1-t0, 100*(s1-s0)/(t1-t0) }'
else
  printf 'steal_percent_of_observed_cpu_time=UNAVAILABLE\n'
fi
file_or_unavailable /proc/pressure/cpu
file_or_unavailable /proc/pressure/memory
printf '\ncompleted_utc=%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
