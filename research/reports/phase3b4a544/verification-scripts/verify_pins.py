#!/usr/bin/env python3
"""Independently recompute global/regional characterization pins from fresh JUnit XML.

Usage: verify_pins.py TEST_RESULTS_DIR OUT_JSON
Extracts system-out lines in emitted order (LF-terminated) from
HydrologyStateDifferentialCharacterizationTest and hashes them.
"""
import hashlib
import json
import re
import sys
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path

EXPECTED = {
    "global": "3f66bda915e8df6a8b4b0d8ae16c4b3827c1a8163596eaf0af0e02d86ad2bf41",
    "regional": "0305a74f99a806a19fcad621a798c85533a89cc7344e00d402cef3059c0c88af",
    "rg01": "8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd",
    "rg05": "f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec",
}


def _rg01_test_passed(results):
    xml = results.parent / "test" / "TEST-com.dungeonMaster.terrainresearch.RegionalTerrainGeneratorTest.xml"
    if not xml.exists():
        return None
    root = __import__("xml.etree.ElementTree", fromlist=["ElementTree"]).parse(xml).getroot()
    return root.get("failures") == "0" and root.get("errors") == "0"


def main():
    results = Path(sys.argv[1])
    out = Path(sys.argv[2])
    xml = next(results.glob("TEST-*HydrologyStateDifferentialCharacterizationTest.xml"))
    regional_xml = next(results.glob("TEST-*RegionalLakeDifferentialCharacterizationTest.xml"))
    root = ET.parse(xml).getroot()
    text = "\n".join((node.text or "") for node in root.iter("system-out"))
    lines = text.splitlines()
    regional_root = ET.parse(regional_xml).getroot()
    regional_text = "\n".join((node.text or "") for node in regional_root.iter("system-out"))
    regional_all = regional_text.splitlines()
    global_lines = [line for line in lines if line.startswith("HYDROLOGY_STATE|")]
    regional_lines = [line for line in regional_all if line.startswith("RG")]
    rg01 = [line for line in regional_lines if "RG01-PIN" in line]
    rg05 = [line for line in regional_lines if line.startswith("RG05") or "RG05" in line]
    rg07 = [line for line in regional_lines if line.startswith("RG07_CANONICAL")]
    digest = lambda rows: hashlib.sha256("".join(row + "\n" for row in rows).encode()).hexdigest()
    kinds = Counter(line.split("|")[0] if "|" in line else line.split(" ")[0] for line in regional_lines)
    result = {
        "xml": str(xml),
        "regional_xml": str(regional_xml),
        "global_lines": len(global_lines),
        "global_sha256": digest(global_lines),
        "global_matches": digest(global_lines) == EXPECTED["global"],
        "regional_lines": len(regional_lines),
        "regional_sha256": digest(regional_lines),
        "regional_matches": digest(regional_lines) == EXPECTED["regional"],
        "regional_line_kinds": dict(kinds),
        "rg01_lines": rg01,
        "rg05_lines": rg05,
        "rg07_crossings": [t for line in rg07 for t in re.findall(r"raster:\d+:\d+#crossing:\d+", line)],
        "rg01_lines_count": len(rg01),
        # The RG01 aggregate pin is asserted directly by :core:test RegionalTerrainGeneratorTest.
        "rg01_pin_source": "core/src/test/kotlin/com/dungeonMaster/terrainresearch/RegionalTerrainGeneratorTest.kt:52",
        "rg01_asserted_by_passing_test": _rg01_test_passed(results),
        "rg05_matches": bool(rg05) and EXPECTED["rg05"] in " ".join(rg05),
    }
    out.write_text(json.dumps(result, indent=2) + "\n")
    print(json.dumps({k: v for k, v in result.items() if k not in ("rg01_lines", "rg05_lines")}, indent=2))
    return 0 if result["global_matches"] and result["regional_matches"] and result["rg05_matches"] else 1


if __name__ == "__main__":
    sys.exit(main())
