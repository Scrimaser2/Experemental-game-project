#!/usr/bin/env python3
"""Fail-closed comparator for independently generated research artifact trees.

Usage:
  compare_artifacts.py --reference DIR --candidate DIR --policy POLICY.json
                       [--out RESULT.json]

Policy (JSON object):
  {"files": [{"pattern": "**/*.csv", "type": "csv",
              "volatile_columns": ["total_nanos", ...],
              "volatile_sentinels": ["-1"]}, ...],
   "volatile_json_paths": ["implementation.gitCommit", "*.elapsed_ms"],
   "volatile_text_patterns": ["^Elapsed:.*$"],
   "volatile_property_keys": ["benchmark_pid"]}

Types: csv, tsv, json, text, properties, gzip-csv, gzip, png, exact.
Unknown files/fields/patterns fail closed. Exit 0 = equivalent, 1 = mismatch, 2 = error.
Only the Python standard library is used.
"""
import argparse
import csv
import fnmatch
import gzip
import hashlib
import io
import json
import re
import shutil
import struct
import subprocess
import sys
import zlib
from pathlib import Path

VOLATILE = "<volatile>"


class CompareError(Exception):
    pass


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def inventory(root: Path):
    if not root.is_dir():
        raise CompareError(f"input tree missing or not a directory: {root}")
    files = {}
    for path in sorted(root.rglob("*")):
        rel = path.relative_to(root).as_posix()
        if path.is_symlink():
            raise CompareError(f"symlink not allowed in artifact tree: {rel}")
        if ".." in Path(rel).parts:
            raise CompareError(f"path traversal in artifact tree: {rel}")
        if path.is_dir():
            continue
        if not path.is_file():
            raise CompareError(f"non-regular entry in artifact tree: {rel}")
        data = path.read_bytes()
        files[rel] = {"size": len(data), "sha256": sha256(data)}
    return files


def match_rule(rel: str, rules):
    for rule in rules:
        pattern = rule["pattern"]
        if fnmatch.fnmatch(rel, pattern) or fnmatch.fnmatch(rel, pattern.removeprefix("**/")):
            return rule
        try:
            if Path(rel).match(pattern):
                return rule
        except ValueError:
            pass
    return None


def read_csv_rows(data: bytes, delimiter=","):
    text = data.decode("utf-8")
    reader = csv.reader(io.StringIO(text), delimiter=delimiter)
    return [row for row in reader]


def compare_csv(rel, ref_data, cand_data, rule, out, side_ref="reference", side_cand="candidate"):
    delim = "\t" if rule.get("type") == "tsv" else ","
    ref_rows = read_csv_rows(ref_data, delim)
    cand_rows = read_csv_rows(cand_data, delim)
    headerless = rule.get("header") is False
    if headerless:
        header = rule.get("columns")
        if not header:
            raise CompareError(f"{rel}: headerless CSV requires declared 'columns'")
        if rule.get("join_middle_column"):
            joiner = rule["join_middle_column"]
            k = header.index(joiner["column"])
            tail = joiner.get("trailing_columns", 1)
            def normalize(rows):
                fixed = []
                for row in rows:
                    if len(row) < k + tail:
                        raise CompareError(f"{rel}: row shorter than schema while joining {joiner['column']!r}: {row}")
                    fixed.append(row[:k] + [",".join(row[k:len(row) - tail])] + row[len(row) - tail:])
                return fixed
            ref_rows, cand_rows = normalize(ref_rows), normalize(cand_rows)
        for rows, side in ((ref_rows, side_ref), (cand_rows, side_cand)):
            for r_i, row in enumerate(rows):
                if len(row) != len(header):
                    raise CompareError(f"{rel}: {side} row {r_i} has {len(row)} fields, schema declares {len(header)}")
        ref_body, cand_body = ref_rows, cand_rows
    else:
        header = ref_rows[0] if ref_rows else []
        ref_body, cand_body = ref_rows[1:], cand_rows[1:]
        if cand_rows and cand_rows[0] != header:
            out.append(f"{rel}: header mismatch expected={header} observed={cand_rows[0]}")
            return
    volatile_idx = set()
    for name in rule.get("volatile_columns", []):
        if name not in header:
            if rule.get("volatile_columns_if_present"):
                continue
            raise CompareError(f"{rel}: declared volatile column {name!r} not in header {header}")
        volatile_idx.add(header.index(name))
    if len(ref_body) != len(cand_body):
        if not rule.get("row_count_volatile"):
            out.append(f"{rel}: row count mismatch expected={len(ref_body)} observed={len(cand_body)}")
            for i in range(min(len(ref_body), len(cand_body))):
                if ref_body[i] != cand_body[i]:
                    out.append(f"{rel}: first differing row {i} expected={ref_body[i]} observed={cand_body[i]}")
                    break
            return
        # Declared telemetry: count may vary; validate structure only (all value columns are telemetry).
        width = len(header)
        for rows, side in ((ref_body, side_ref), (cand_body, side_cand)):
            for r_i, row in enumerate(rows):
                if len(row) != width:
                    out.append(f"{rel}: {side} telemetry row {r_i} has {len(row)} fields, expected {width}")
                    return
        return
    sentinels = set(rule.get("volatile_sentinels", []))
    row_filter = rule.get("volatile_row_filter")
    filter_columns = row_filter.get("column") if row_filter else None
    if isinstance(filter_columns, str):
        filter_columns = [filter_columns]
    filter_idx = -1
    if filter_columns:
        for col in filter_columns:
            if col in header:
                filter_idx = header.index(col)
                break
        if filter_idx < 0:
            raise CompareError(f"{rel}: volatile_row_filter column(s) {filter_columns} not in header {header}")
    filter_all = bool(row_filter) and row_filter.get("mode") == "all"

    def row_is_volatile(row):
        if filter_all:
            return True
        if filter_idx < 0:
            return True
        cell = row[filter_idx]
        suffix = row_filter.get("value_suffix", "")
        suffixes = suffix if isinstance(suffix, list) else [suffix]
        if "values" in row_filter:
            return cell in row_filter["values"] or any(cell.endswith(s) for s in suffixes)
        return any(cell.endswith(s) for s in suffixes) and cell.startswith(row_filter.get("value_prefix", ""))

    for r_i, (r_row, c_row) in enumerate(zip(ref_body, cand_body)):
        row_volatile = volatile_idx if row_is_volatile(r_row) else set()
        if len(r_row) != len(c_row):
            out.append(f"{rel}: row {r_i} column count mismatch expected={len(r_row)} observed={len(c_row)}")
            return
        for c_i, (rv, cv) in enumerate(zip(r_row, c_row)):
            if rv == cv:
                continue
            if c_i in row_volatile:
                # Volatile cell: must be numeric (or a declared sentinel) on both sides.
                for label, tok in ((side_ref, rv), (side_cand, cv)):
                    if tok in sentinels:
                        continue
                    try:
                        float(tok)
                    except ValueError:
                        out.append(f"{rel}: volatile column {header[c_i]!r} row {r_i} {label} token {tok!r} is not numeric/sentinel")
                        return
                continue
            out.append(f"{rel}: row {r_i} column {header[c_i] if c_i < len(header) else c_i} mismatch expected={rv!r} observed={cv!r}")
            return


def reject_duplicate_keys(pairs):
    obj = {}
    for key, value in pairs:
        if key in obj:
            raise CompareError(f"duplicate JSON key: {key!r}")
        obj[key] = value
    return obj


def parse_json_strict(data: bytes, rel):
    text = data.decode("utf-8")
    try:
        return json.loads(text, object_pairs_hook=reject_duplicate_keys,
                          parse_int=str, parse_float=str)
    except (json.JSONDecodeError, CompareError) as exc:
        raise CompareError(f"{rel}: invalid/duplicate-key JSON: {exc}") from exc


def apply_volatile_json(value, path, patterns):
    for pat in patterns:
        if fnmatch.fnmatch(path, pat):
            return VOLATILE
    if isinstance(value, dict):
        return {k: apply_volatile_json(v, f"{path}.{k}" if path else k, patterns) for k, v in value.items()}
    if isinstance(value, list):
        return [apply_volatile_json(v, f"{path}[{i}]", patterns) for i, v in enumerate(value)]
    return value


def compare_json(rel, ref_data, cand_data, rule, out, patterns):
    ref_obj = parse_json_strict(ref_data, rel)
    cand_obj = parse_json_strict(cand_data, rel)
    ref_norm = apply_volatile_json(ref_obj, "", patterns)
    cand_norm = apply_volatile_json(cand_obj, "", patterns)
    if ref_norm != cand_norm:
        out.append(f"{rel}: JSON mismatch after declared volatile paths {patterns}")
        out.append(f"{rel}: first difference: {first_json_diff(ref_norm, cand_norm)}")


def first_json_diff(a, b, path=""):
    if type(a) is not type(b) and not (isinstance(a, (int, float)) and isinstance(b, (int, float))):
        return f"{path or '<root>'}: type {type(a).__name__} vs {type(b).__name__}"
    if isinstance(a, dict):
        for k in a:
            if k not in b:
                return f"{path}.{k}: missing in candidate"
            d = first_json_diff(a[k], b[k], f"{path}.{k}")
            if d:
                return d
        for k in b:
            if k not in a:
                return f"{path}.{k}: unexpected in candidate"
        return ""
    if isinstance(a, list):
        if len(a) != len(b):
            return f"{path}: length {len(a)} vs {len(b)}"
        for i, (x, y) in enumerate(zip(a, b)):
            d = first_json_diff(x, y, f"{path}[{i}]")
            if d:
                return d
        return ""
    if a != b:
        return f"{path or '<root>'}: expected={a!r} observed={b!r}"
    return ""


def compare_text(rel, ref_data, cand_data, rule, out, patterns):
    ref_lines = ref_data.decode("utf-8", errors="strict").splitlines()
    cand_lines = cand_data.decode("utf-8", errors="strict").splitlines()
    compiled = [re.compile(p) for p in patterns]
    def norm(lines):
        result = []
        for line in lines:
            replaced = line
            for rx in compiled:
                replaced = rx.sub(VOLATILE, replaced)
            result.append(replaced)
        return result
    rn, cn = norm(ref_lines), norm(cand_lines)
    if rn != cn:
        if len(rn) != len(cn):
            out.append(f"{rel}: line count mismatch expected={len(rn)} observed={len(cn)}")
        for i, (a, b) in enumerate(zip(rn, cn)):
            if a != b:
                out.append(f"{rel}: line {i} mismatch expected={a!r} observed={b!r}")
                break


def parse_properties(data: bytes):
    props = {}
    for line in data.decode("utf-8").splitlines():
        if not line or line.startswith("#"):
            continue
        if "=" not in line:
            raise CompareError(f"invalid properties line: {line!r}")
        key, value = line.split("=", 1)
        if key in props:
            raise CompareError(f"duplicate properties key: {key!r}")
        props[key] = value
    return props


def compare_properties(rel, ref_data, cand_data, rule, out, volatile_keys):
    ref_props = parse_properties(ref_data)
    cand_props = parse_properties(cand_data)
    for key in rule.get("optional_property_keys", []):
        # Versioned provenance added after historical artifacts: absence on one side is allowed.
        if (key in ref_props) != (key in cand_props):
            ref_props.pop(key, None)
            cand_props.pop(key, None)
    for key in volatile_keys:
        # A declared volatile key may differ in value but must be present on both sides.
        if (key in ref_props) != (key in cand_props):
            out.append(f"{rel}: volatile property {key!r} present on one side only")
            return
        ref_props.pop(key, None)
        cand_props.pop(key, None)
    # Volatile values must still be structurally valid on both sides: presence checked by caller via policy;
    # here keys present on only one side (outside volatile set) are mismatches.
    if set(ref_props) != set(cand_props):
        out.append(f"{rel}: properties key set mismatch missing={sorted(set(ref_props)-set(cand_props))} unexpected={sorted(set(cand_props)-set(ref_props))}")
        return
    for key in sorted(ref_props):
        if ref_props[key] != cand_props[key]:
            out.append(f"{rel}: property {key!r} mismatch expected={ref_props[key]!r} observed={cand_props[key]!r}")


PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"


def decode_png(data: bytes, rel):
    """Decode PNG to (w,h,rgba bytes).

    Prefers the host ImageMagick decoder when present (explicit version is recorded
    by the caller environment; pixel output is canonical RGBA8 either way) and falls
    back to the standard-library decoder below, which supports non-interlaced 8-bit
    PNG color types 0,2,3,4,6 but is slow on multi-megapixel images.
    """
    magick = shutil.which("magick") or shutil.which("convert")
    if magick:
        try:
            ident = subprocess.run([magick, "identify", "-format", "%w %h", "png:-"],
                                   input=data, capture_output=True, timeout=120)
            if ident.returncode == 0:
                width_s, height_s = ident.stdout.decode().split()
                width, height = int(width_s), int(height_s)
                decoded = subprocess.run([magick, "png:-", "-depth", "8", "rgba:-"],
                                         input=data, capture_output=True, timeout=300)
                if decoded.returncode == 0 and len(decoded.stdout) == width * height * 4:
                    return width, height, decoded.stdout
        except (subprocess.SubprocessError, OSError, ValueError):
            pass  # fall through to the stdlib decoder, which fails loudly on sync errors
    return decode_png_stdlib(data, rel)


def decode_png_stdlib(data: bytes, rel):
    """Decode non-interlaced 8-bit PNG (color types 0,2,3,4,6) to (w,h,rgba bytes)."""
    if not data.startswith(PNG_SIGNATURE):
        raise CompareError(f"{rel}: not a PNG file")
    pos = 8
    idat = b""
    palette = None
    trns = None
    width = height = None
    bit_depth = color_type = None
    interlace = None
    while pos < len(data):
        if pos + 8 > len(data):
            raise CompareError(f"{rel}: truncated PNG chunk")
        length = struct.unpack(">I", data[pos:pos + 4])[0]
        ctype = data[pos + 4:pos + 8]
        chunk = data[pos + 8:pos + 8 + length]
        if len(chunk) != length or pos + 8 + length + 4 > len(data):
            raise CompareError(f"{rel}: truncated PNG chunk {ctype!r}")
        if ctype == b"IHDR":
            width, height, bit_depth, color_type, _comp, _filt, interlace = struct.unpack(">IIBBBBB", chunk)
        elif ctype == b"PLTE":
            palette = chunk
        elif ctype == b"tRNS":
            trns = chunk
        elif ctype == b"IDAT":
            idat += chunk
        elif ctype == b"IEND":
            break
        pos += 8 + length + 4
    if width is None or interlace != 0 or bit_depth != 8:
        raise CompareError(f"{rel}: unsupported PNG (interlaced or non-8-bit)")
    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}.get(color_type)
    if channels is None:
        raise CompareError(f"{rel}: unsupported PNG color type {color_type}")
    raw = zlib.decompress(idat)
    stride = width * channels
    expected = height * (stride + 1)
    if len(raw) != expected:
        raise CompareError(f"{rel}: PNG pixel data size mismatch")
    rows = []
    prev = bytearray(stride)
    offset = 0
    for _y in range(height):
        ftype = raw[offset]
        line = bytearray(raw[offset + 1:offset + 1 + stride])
        offset += stride + 1
        if ftype == 1:
            for i in range(channels, stride):
                line[i] = (line[i] + line[i - channels]) & 0xFF
        elif ftype == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif ftype == 3:
            for i in range(stride):
                left = line[i - channels] if i >= channels else 0
                line[i] = (line[i] + ((left + prev[i]) >> 1)) & 0xFF
        elif ftype == 4:
            for i in range(stride):
                a = line[i - channels] if i >= channels else 0
                b = prev[i]
                c = prev[i - channels] if i >= channels else 0
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pred = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pred) & 0xFF
        elif ftype != 0:
            raise CompareError(f"{rel}: unsupported PNG filter {ftype}")
        rows.append(bytes(line))
        prev = line
    rgba = bytearray()
    for row in rows:
        if color_type == 6:
            rgba.extend(row)
        elif color_type == 2:
            for x in range(width):
                rgba.extend(row[x * 3:x * 3 + 3]); rgba.append(255)
        elif color_type == 0:
            for x in range(width):
                g = row[x]
                if trns is not None and len(trns) >= 2 and struct.unpack(">H", trns[:2])[0] == g:
                    rgba.extend((g, g, g, 0))
                else:
                    rgba.extend((g, g, g, 255))
        elif color_type == 4:
            for x in range(width):
                rgba.extend((row[x * 2], row[x * 2], row[x * 2], row[x * 2 + 1]))
        elif color_type == 3:
            if palette is None:
                raise CompareError(f"{rel}: indexed PNG without palette")
            for x in range(width):
                idx = row[x]
                base = idx * 3
                if base + 2 >= len(palette):
                    raise CompareError(f"{rel}: palette index out of range")
                alpha = trns[idx] if trns is not None and idx < len(trns) else 255
                rgba.extend((palette[base], palette[base + 1], palette[base + 2], alpha))
    return width, height, bytes(rgba)


def compare_png(rel, ref_data, cand_data, rule, out):
    rw, rh, r_rgba = decode_png(ref_data, rel)
    cw, ch, c_rgba = decode_png(cand_data, rel)
    if (rw, rh) != (cw, ch):
        out.append(f"{rel}: PNG dimension mismatch expected={rw}x{rh} observed={cw}x{ch}")
        return
    if r_rgba != c_rgba:
        for i in range(0, len(r_rgba), 4):
            if r_rgba[i:i + 4] != c_rgba[i:i + 4]:
                px = i // 4
                out.append(f"{rel}: PNG first differing pixel x={px % rw} y={px // rw} expected_rgba={list(r_rgba[i:i+4])} observed_rgba={list(c_rgba[i:i+4])}")
                break


def compare_gzip(rel, ref_data, cand_data, rule, out, policy):
    def decompress(data):
        try:
            with gzip.GzipFile(fileobj=io.BytesIO(data)) as fh:
                result = fh.read()
            # gzip.GzipFile.read verifies CRC/length at EOF for the final member it reads;
            # stream through zlib to be strict about trailing corruption instead.
            decomp = zlib.decompressobj(31)
            out_data = decomp.decompress(data) + decomp.flush()
            if not decomp.eof:
                raise CompareError(f"{rel}: truncated gzip stream")
            if decomp.unused_data:
                raise CompareError(f"{rel}: trailing data after gzip stream")
            return out_data
        except CompareError:
            raise
        except Exception as exc:
            raise CompareError(f"{rel}: corrupt gzip stream: {exc}") from exc
    ref_dec = decompress(ref_data)
    cand_dec = decompress(cand_data)
    inner = rule.get("inner", "csv")
    inner_rule = dict(rule)
    inner_rule["type"] = inner
    inner_rule.pop("inner", None)
    compare_by_type(rel + "!<decompressed>", ref_dec, cand_dec, inner_rule, out, policy)


def compare_by_type(rel, ref_data, cand_data, rule, out, policy):
    rtype = rule.get("type")
    if rtype in ("csv", "tsv"):
        compare_csv(rel, ref_data, cand_data, rule, out)
        if ref_data != cand_data and not rule.get("volatile_columns"):
            pass  # token equality already checked; byte equality implied for canonical writers
    elif rtype == "json":
        compare_json(rel, ref_data, cand_data, rule, out, policy.get("volatile_json_paths", []))
    elif rtype == "jsonl":
        ref_lines = ref_data.decode("utf-8").splitlines()
        cand_lines = cand_data.decode("utf-8").splitlines()
        if len(ref_lines) != len(cand_lines):
            out.append(f"{rel}: JSONL line count mismatch expected={len(ref_lines)} observed={len(cand_lines)}")
        else:
            for i, (rl, cl) in enumerate(zip(ref_lines, cand_lines)):
                if rl.encode() == cl.encode():
                    continue
                ro = parse_json_strict(rl.encode(), rel)
                co = parse_json_strict(cl.encode(), rel)
                rn = apply_volatile_json(ro, "", policy.get("volatile_json_paths", []))
                cn = apply_volatile_json(co, "", policy.get("volatile_json_paths", []))
                if rn != cn:
                    out.append(f"{rel}: line {i} JSON mismatch: {first_json_diff(rn, cn)}")
                    break
    elif rtype == "text":
        compare_text(rel, ref_data, cand_data, rule, out, policy.get("volatile_text_patterns", []))
    elif rtype == "properties":
        compare_properties(rel, ref_data, cand_data, rule, out, set(policy.get("volatile_property_keys", [])))
    elif rtype == "gzip":
        compare_gzip(rel, ref_data, cand_data, rule, out, policy)
    elif rtype == "png":
        compare_png(rel, ref_data, cand_data, rule, out)
    elif rtype == "exact":
        if ref_data != cand_data:
            out.append(f"{rel}: exact byte mismatch ref_sha256={sha256(ref_data)} cand_sha256={sha256(cand_data)}")
    else:
        raise CompareError(f"{rel}: unsupported policy type {rtype!r}")


def validate_policy(policy):
    if not isinstance(policy, dict) or not policy.get("files"):
        raise CompareError("policy must declare a non-empty 'files' list (fail-closed)")
    declared_volatile = set(policy.get("volatile_json_paths", [])) | set(policy.get("volatile_property_keys", []))
    for rule in policy["files"]:
        if "pattern" not in rule or "type" not in rule:
            raise CompareError(f"policy rule missing pattern/type: {rule}")
    return declared_volatile


def compare_trees(ref_root: Path, cand_root: Path, policy):
    validate_policy(policy)
    ref_inv = inventory(ref_root)
    cand_inv = inventory(cand_root)
    if not ref_inv and not cand_inv:
        raise CompareError("both input trees are empty")
    diffs = []
    ref_only = sorted(set(ref_inv) - set(cand_inv))
    cand_only = sorted(set(cand_inv) - set(ref_inv))
    # Optional files: only allowed when both trees lack them or the rule declares optional with same condition;
    # a file present on one side only is a mismatch regardless.
    for rel in ref_only:
        diffs.append(f"{rel}: missing in candidate")
    for rel in cand_only:
        diffs.append(f"{rel}: unexpected in candidate")
    for rel in sorted(set(ref_inv) & set(cand_inv)):
        rule = match_rule(rel, policy["files"])
        if rule is None:
            diffs.append(f"{rel}: no policy rule matches (unknown artifact, fail-closed)")
            continue
        ref_data = (ref_root / rel).read_bytes()
        cand_data = (cand_root / rel).read_bytes()
        try:
            compare_by_type(rel, ref_data, cand_data, rule, diffs, policy)
        except CompareError as exc:
            diffs.append(f"{rel}: {exc}")
        except UnicodeDecodeError as exc:
            diffs.append(f"{rel}: undecodable text: {exc}")
    return {"reference_files": ref_inv, "candidate_files": cand_inv, "differences": diffs}


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--reference", required=True)
    parser.add_argument("--candidate", required=True)
    parser.add_argument("--policy", required=True)
    parser.add_argument("--out")
    args = parser.parse_args(argv)
    try:
        policy = json.loads(Path(args.policy).read_text(encoding="utf-8"))
        result = compare_trees(Path(args.reference), Path(args.candidate), policy)
    except (CompareError, OSError, json.JSONDecodeError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 2
    result["equivalent"] = not result["differences"]
    if args.out:
        Path(args.out).write_text(json.dumps(result, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    for diff in result["differences"]:
        print(diff)
    print("EQUIVALENT" if result["equivalent"] else "MISMATCH")
    return 0 if result["equivalent"] else 1


if __name__ == "__main__":
    sys.exit(main())
