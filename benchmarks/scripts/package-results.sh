#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 ]]; then
  echo "usage: package-results.sh RESULTS_ROOT" >&2
  exit 2
fi
results=$(cd "$1" && pwd -P)
archives="$results/archives"
mkdir -p "$archives"
stamp=$(date -u +%Y%m%dT%H%M%SZ)
archive="$archives/phase3b4a41b3-results-$stamp.tar.gz"
[[ ! -e $archive && ! -e $archive.partial ]] || { echo "result archive path already exists: $archive" >&2; exit 1; }
temp_dir=$(mktemp -d "${TMPDIR:-/tmp}/phase3b4a41b3-results.XXXXXX")
trap 'rm -rf "$temp_dir"' EXIT
stage="$temp_dir/phase3b4a41b3-results"
mkdir -p "$stage"
for path in "$results"/host-preflight* "$results"/host-qualification-approval.txt \
  "$results"/comparison-qualification-approval.txt "$results"/pilot-round-2-adjustment.txt \
  "$results"/budget-state.properties "$results"/runs; do
  [[ -e $path ]] || continue
  cp -R "$path" "$stage/"
done
(cd "$stage" && find . -type f ! -name payloads.sha256 -print0 | sort -z | xargs -0 sha256sum > payloads.sha256)
tar -czf "$archive.partial" -C "$temp_dir" phase3b4a41b3-results
mv "$archive.partial" "$archive"
(cd "$archives" && sha256sum "$(basename "$archive")" > "$(basename "$archive").sha256")
printf 'archive=%s\n' "$archive"
cat "$archive.sha256"
