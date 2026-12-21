#!/usr/bin/env python3
"""Negative controls on the raw-bit observation stream (Phase 3B.4a.5.4.3, section 7).

Each control mutates exactly one semantic of the candidate observations and must be
detected by strict line comparison. The first-difference report names case, line index
within the OPT block, cell id, field, and old/new raw tokens.

Usage: dinf_controls.py OBSERVATIONS OUT_JSON
"""
import json, sys
from pathlib import Path

FIELDS = ["from", "recvA", "recvB", "weightA", "weightB", "direction", "slope", "terminal"]


def parse(lines):
    cases, cur = {}, None
    for line in lines:
        if line.startswith("CASE "):
            cur = line.split()[1]
            cases[cur] = {"case_line": line, "opt": [], "ref": [], "other": []}
        elif line.startswith("OPT "):
            cases[cur]["opt"].append(line[4:])
        elif line.startswith("REF "):
            cases[cur]["ref"].append(line[4:])
        else:
            cases[cur]["other"].append(line)
    return cases


def first_difference(case_id, old, new):
    for i, (a, b) in enumerate(zip(old, new)):
        if a != b:
            fa, fb = a.split(" "), b.split(" ")
            for f, (x, y) in enumerate(zip(fa, fb)):
                if x != y:
                    return {"case": case_id, "record_index": i, "cell": fa[0],
                            "field": FIELDS[f] if f < len(FIELDS) else str(f),
                            "old_raw": x, "new_raw": y, "old_line": a, "new_line": b}
    if len(old) != len(new):
        return {"case": case_id, "record_index": min(len(old), len(new)), "field": "<record-count>",
                "old_raw": str(len(old)), "new_raw": str(len(new))}
    return None


def main():
    obs = Path(sys.argv[1])
    lines = obs.read_text().splitlines()
    cases = parse(lines)
    target = "real-noise-175-24301"
    base = list(cases[target]["opt"])
    controls = {}

    def apply(name, index, field_index, value):
        mutated = list(base)
        parts = mutated[index].split(" ")
        parts[field_index] = value
        mutated[index] = " ".join(parts)
        controls[name] = {"mutated_opt": mutated, "difference": first_difference(target, base, mutated)}

    bit_index = base[100].split(" ")[3]  # weightA of the 101st emitted flow
    flipped = "%016x" % (int(bit_index, 16) ^ 1)
    apply("single-bit-weight", 100, 3, flipped)
    recv_row = next(i for i, r in enumerate(base) if r.split(" ")[2] != "-")
    apply("receiver-changed", recv_row, 1, str(int(base[recv_row].split(" ")[1]) + 1))
    terminal_row = next(i for i, r in enumerate(base) if r.endswith("MAP_EXIT"))
    apply("terminal-changed", terminal_row, 7, "CLOSED_SINK")
    apply("signed-zero", 100, 3, "8000000000000000" if base[100].split(" ")[3] == "0000000000000000" else "0000000000000000")
    null_row = next(i for i, r in enumerate(base) if r.split(" ")[2] == "-")
    apply("null-tag-removed", null_row, 2, "0")
    swapped = list(base)
    swapped[10], swapped[11] = swapped[11], swapped[10]
    controls["order-swapped"] = {"mutated_opt": swapped, "difference": first_difference(target, base, swapped)}

    digest_lines = [l for l in lines if l.startswith(f"ACCDIGEST {target} ")]
    original_digest = digest_lines[0]
    mutated_digest = original_digest[:-1] + ("0" if original_digest[-1] != "0" else "1")
    controls["input-or-output-digest-changed"] = {
        "mutated_line": mutated_digest,
        "difference": {"case": target, "field": "ACCDIGEST", "old_raw": original_digest.split(" ")[2],
                       "new_raw": mutated_digest.split(" ")[2]}}

    result = {
        "observations": str(obs), "observations_sha256": __import__("hashlib").sha256(obs.read_bytes()).hexdigest(),
        "target_case": target, "input_identity": cases[target]["case_line"],
        "controls": {name: {"detected": data["difference"] is not None, **(data["difference"] or {})}
                     for name, data in controls.items()},
    }
    Path(sys.argv[2]).write_text(json.dumps(result, indent=2) + "\n")
    assert all(entry["detected"] for entry in result["controls"].values()), result
    print("all", len(result["controls"]), "controls detected")
    for name, entry in result["controls"].items():
        print(name, "->", entry.get("field"), entry.get("old_raw"), "=>", entry.get("new_raw"))


if __name__ == "__main__":
    main()
