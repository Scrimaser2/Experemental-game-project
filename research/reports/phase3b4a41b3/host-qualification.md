# VPS host qualification

## Result

The read-only 60-second preflight was manually reviewed and marked `host_qualification=PASS` for the corrected release and observed snapshot. It does not establish stable physical CPU ownership or qualify benchmark performance.

## Observations

- Debian GNU/Linux 13.8, kernel `6.12.117+deb13-cloud-amd64`, `x86_64`, full KVM virtualization.
- Eight online guest CPUs, AMD EPYC 9654 model string, effective affinity `0-7`. The guest reports one thread per presented CPU; physical topology and host contention beyond guest telemetry remain unknown.
- `cpu.max=max 100000` at the observed cgroup levels; no CPU quota or throttling was reported in the snapshot. Six CPUs (`0-5`) were pinned for the benchmark; two remained available to the guest OS.
- During idle observation, `mpstat` averaged 99.92% idle and 0% steal. `/proc/stat` steal delta was 0 over 47,991 total ticks. CPU and memory pressure were low in that interval. This short idle interval cannot prove exclusive or sustained capacity.
- `MemAvailable=15,503,812 kB`; swap was absent. The process had no cgroup memory cap.
- The guest reported a 220 GB `vda` with `ROTA=1`; the advertised NVMe device type was not verified from inside the VM. CPU frequency telemetry was unavailable.
- The Java process ran as root with no container, no network namespace isolation and no memory/swap limit. The benchmark host had no preinstalled JDK; the pinned Corretto runtime was prepared from the local release package.

## Provenance

- Full corrected snapshot: [host-preflight-corrected-vps.txt](host-preflight-corrected-vps.txt)
- Approval marker: [host-qualification-approval-corrected.txt](host-qualification-approval-corrected.txt)
- Approved report SHA-256: `3a8f163e52da3cb678d857fc1d81600ec51a72e4089a4d6afb58419ca06d49f6`
