# Host environment and observed interference

The qualification host was a MacBook Pro M1 Pro (`MacBookPro18,3`), ARM64, macOS 26.3.1, eight cores and 16 GiB RAM. Benchmarking used AC power and low power mode was disabled. The host interfaces available to the managed environment did not expose dependable thermal state or a complete swap reading, and no CPU affinity was available. These are recorded limitations.

Host snapshots were captured before and after each run and during selected long processes using process listings, `vm_stat`, `memory_pressure`, power settings, OS version and CPU metadata. The user elected to continue with the machine's current load. Android emulator, virtualization/VM, browser renderer and Codex processes were active in snapshots. Peak examples include the emulator at 492.9% CPU during a full-corpus block and substantial VM activity.

No unrelated user process was terminated. There was no benchmark JVM overlap. The data do not establish exclusive CPU access or identify how much wall-time variation each competing process caused. See retained `host-before.txt`, `host-during*.txt` and `host-after.txt` files under each run directory.
