# Legacy LAKE_SOURCE_PARENT row adapter contract (AUD-543-02)

Date: 2026-12-21.

## Source fact

`c1dba86` changed one line of `ReplayRegionExports.exportLakeSourceParentRows`:
one additional empty `""` element in the row list. The header of
`regional-routing-context.csv` has 23 columns; the LAKE_SOURCE_PARENT row template
ends with `parentCell, next, next`. The historical (pre-fix) row emitted six empty
placeholders after `logicalDestination`, so `parentCell` landed in the
`annual_volume_m3_y` header position (0-based index 19) and the row had 22 fields.
The fixed row emits seven placeholders and has 23 fields. The omitted field is the
empty `annual_volume_m3_y` placeholder; this is established from the header position
and the unchanged tail triple, not by fitting the output.

Header (all sides): `seed,transfer_id,region,record_type,lake_id,parent_cell,
parent_receiver,receiver_owner,receiver_lake_node,parent_to_l1_child,route_anchor,
expected_terminal,typed_destination,crossing_id,port_cell,routing_entry,
destination_cell,port_x_m,port_y_m,annual_volume_m3_y,parent_from_cell,parent_to_cell,
parent_drainage_destination` (23 columns).

## Actual retained data (independently parsed with Python csv)

| Run | Side | Revision | LAKE_SOURCE_PARENT rows | Width | Other rows |
|---|---|---|---:|---:|---|
| full | reference | `c948725` | 25,674 | 22 | 19,078 at width 23 (PHYSICAL_PORT 9,434, AUTHORITATIVE_SPATIAL_PORT 9,644) |
| full | candidate | `c1dba86` | 25,674 | 23 | 19,078 at width 23 |
| gzip | reference | `c948725` | 858 | 22 | 772 at width 23 |
| gzip | candidate | `c1dba86` | 858 | 23 | 772 at width 23 |

The 22-field rows occur only for `record_type=LAKE_SOURCE_PARENT` on the historical
reference side. Normalized row counts and compact row digests are recorded in the
comparison receipts (`raw/comparisons/replay-*.json`); for gzip the reference
normalized 858 rows (digest `35208d19…`) and the candidate normalized 0 rows.

## Bounded adapter semantics

Policy key `legacy_row_adapter` (version 1), top level:

```json
{"version": 1, "file_pattern": "**/regional-routing-context.csv",
 "row_kind_column": "record_type", "row_kinds": ["LAKE_SOURCE_PARENT"],
 "insert_empty_before_column": "annual_volume_m3_y", "expected_width": 23,
 "eligible_revisions": {"reference": ["c948725a…"], "candidate": []},
 "diagnostic": false}
```

- Engages only for the named file, only when the row-kind and inserted columns exist
  in the header (a different schema is never silently adapted), and only for the
  declared row kinds.
- A side is normalized only when its CLI-supplied revision is explicitly listed as
  eligible. Eligible rows are padded when exactly `expected_width - 1` fields are
  present (one omitted field); rows already at `expected_width` stay untouched.
- A non-eligible side must have the exact `expected_width` for every row, including
  LAKE_SOURCE_PARENT. The candidate at `c1dba86` or newer is never padded.
- Every other row kind (including PHYSICAL_PORT) must keep the exact original width
  on every side.
- Wrong widths (21, 24), unknown row kinds, wrong revisions and token changes after
  alignment are rejected; new-vs-new compares without normalization.
- Two-sided normalization is possible only with `diagnostic: true` and BOTH sides
  explicitly eligible; the receipt records it as a diagnostic, non-qualifying
  context, and the comparator prints `DIAGNOSTIC: NOT QUALIFIED`.

## Migration

The old generic rule key `legacy_insert_empty_before_column` is removed and is now
rejected as an unknown key. The registered Replay policy uses the adapter above.
CMP26 retains its ID and intent ("alignment only where declared") under the new
versioned semantics, including the negative controls for a non-legacy row kind,
wrong width, wrong revision, deterministic token change and two-sided diagnostic.

## Revalidation

The retained 5.4.3 full and gzip trees were compared after the repair with the exact
side pins. Results are in `replay-clean-revalidation.md`.
