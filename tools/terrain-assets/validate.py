#!/usr/bin/env python3
"""Validate runtime terrain PNG dimensions and stable grid-region manifest without dependencies."""
import json
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def png_info(path: Path):
    with path.open("rb") as stream:
        if stream.read(8) != b"\x89PNG\r\n\x1a\n":
            raise ValueError(f"{path}: invalid PNG signature")
        length = struct.unpack(">I", stream.read(4))[0]
        if stream.read(4) != b"IHDR" or length != 13:
            raise ValueError(f"{path}: missing IHDR")
        width, height, depth, color, compression, filtering, interlace = struct.unpack(">IIBBBBB", stream.read(13))
        if depth != 8 or color not in (2, 6) or compression or filtering or interlace:
            raise ValueError(f"{path}: expected 8-bit RGB/RGBA non-interlaced PNG")
        return width, height, color


def main():
    assets = ROOT / "assets"
    atlas_path = assets / "sprites/terrain_atlas.png"
    manifest_path = assets / "sprites/terrain_atlas.json"
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    width, height, color = png_info(atlas_path)
    tile = manifest["tileSize"]
    columns, rows = manifest["columns"], manifest["rows"]
    if (width, height) != (columns * tile, rows * tile):
        raise ValueError(f"atlas dimensions {width}x{height} do not match manifest grid")
    if color != 6:
        raise ValueError("runtime atlas must be RGBA")
    used_rows = {}
    for group in ("biomes", "features", "transitions", "materials"):
        for name, region in manifest[group].items():
            row = region["row"]
            if not 0 <= row < rows or region["variants"] != columns:
                raise ValueError(f"invalid region {group}.{name}: {region}")
            used_rows[f"{group}.{name}"] = row
    if len(set(used_rows.values())) != len(used_rows):
        raise ValueError("manifest regions overlap")
    source = assets / "terrain/source/grass_base_ai.png"
    sw, sh, _ = png_info(source)
    if sw < 256 or sh < 256:
        raise ValueError("AI grass source must be at least 256x256")
    for source in (assets / "terrain/source/grass_dry_ai.png", assets / "terrain/source/dirt_base_ai.png"):
        sw, sh, _ = png_info(source)
        if sw < 256 or sh < 256:
            raise ValueError(f"material source must be at least 256x256: {source}")
    for path, expected in ((assets / "terrain/atlas/grass_base_variants.png", (columns * tile, tile)),
                           (assets / "terrain/atlas/grass_base_tiling_3x3.png", (tile * 3, tile * 3))):
        if png_info(path)[:2] != expected:
            raise ValueError(f"unexpected dimensions for {path}")
    print(f"VALID atlas={width}x{height} rgba regions={len(used_rows)} source={sw}x{sh}")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"INVALID: {exc}", file=sys.stderr)
        raise SystemExit(1)
