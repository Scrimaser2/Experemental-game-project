#!/usr/bin/env bash
# Stage the complete terrain asset tree for isolated atlas/diagnostic runs.
# Usage: stage_assets.sh <source-root> <stage-root>
# Copies assets/ (sprites + terrain source/atlas) so that native graphics tools
# write only inside the staged tree, never into the owner worktree.
set -euo pipefail
source_root=$1
stage_root=$2
[[ -d $source_root/assets ]] || { echo "missing $source_root/assets" >&2; exit 2; }
[[ -e $stage_root ]] && { echo "stage already exists: $stage_root" >&2; exit 2; }
mkdir -p "$stage_root"
cp -R "$source_root/assets" "$stage_root/assets"
echo "staged $(find "$stage_root/assets" -type f | wc -l | tr -d ' ') asset files into $stage_root/assets"
