# Replay entrypoint contract

The external contract is preserved byte-for-byte at the callable boundary.

## Gradle entrypoint

- Task: `:core:terrainHierarchyPhase3A2bReplay` (JavaExec, group `research`).
- Main class: `com.dungeonMaster.terrainresearch.TerrainHierarchyPhase3A2bReplay`
  (`@JvmStatic fun main`, now delegating to `ReplayDriver.run`).
- Working directory: repository root. Classpath: research runtime classpath (isolated CPU
  research source set). Heap: 2g.
- `-PresearchArgs="..."` forwards whitespace-separated arguments.
- `-PcompressedResearchArtifacts=true` sets `terrain.research.csv.gz=true`.

## CLI

| Position | Meaning | Default | Validation |
|---|---|---|---|
| `args[0]` | Output directory | `research/build/artifacts/hierarchy-phase-3a2b-transit` | Must not exist or be a directory (`require`); created with `mkdirs()` |
| `args[1]` | Comma-separated case filter `seed:rasterX:rasterY` | all 14 source cases | Malformed entries are silently dropped; filtering preserves the source corpus order |

System property `terrain.research.csv.gz` switches the nine streamed per-cell CSV sinks to
`.csv.gz` (gzip UTF-8 CSV).

## Source-defined corpus (order is the run order)

```
24301:27905:28079, 24301:26505:26679, 24301:25279:25105,
31693:2896:2720, 31693:1504:1328,
229668:22567:22393, 229668:22560:22734, 229668:22735:22734, 229668:22385:22559,
871107:16760:16936, 871107:15360:15536, 871107:16768:16944,
285101:22495:22321, 285101:22487:22313
```

Cases are grouped by seed and the seed groups are traversed in sorted order; the transfer order
within a seed is the corpus order. The corpus and the grouping/ordering logic are unchanged
(`ReplayOptions`, `ReplayDriver`).

## Observable behavior preserved

- Output directory creation and the directory-only precondition.
- All artifact paths, names, headers, row order and gzip suffix behavior.
- The exit path: an uncaught exception still terminates the JVM with a nonzero exit; the
  `require` message `"Output path must be a directory: $out"` is unchanged.
- Standard output/error: the runner itself prints nothing; Gradle logging is unchanged.
- `qualification-checkpoints.csv` remains an atomic per-transfer replacement written after
  each transfer, with `RERUN_REQUIRED_CHECKPOINT_NOT_RESTARTABLE` resume status.
