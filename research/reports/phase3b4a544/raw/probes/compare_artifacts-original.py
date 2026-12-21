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

Row-filter semantics (volatile_row_filter): "mode":"all" explicitly matches every row.
Otherwise a "column" (string or list of candidate columns, first present wins) is required
together with at least one selector: "values" (exact cell values), "value_suffix"
(string or list; empty string is rejected at policy validation) or "value_prefix".
When "values" is present it is a union with any declared suffix/prefix selectors;
without "values", declared suffix and prefix must both match. A row is volatile only
when the selector matches on BOTH sides, so changing a row's classifier on one side
cannot move a deterministic row into the ignored class.

Provenance admission (AUD-542-01/02): a top-level "provenance_admission" block names the
checkpoint CSV whose revision column must equal the side-specific expected revision
supplied on the CLI (--expected-reference-revision / --expected-candidate-revision,
never taken from the artifacts themselves), whose legacy fingerprint column must be a
64-hex digest, and an optional v2 source-identity sidecar JSON that is recomputed and
checked per side. Provenance columns listed in a rule's "provenance_columns" are
excluded from cell equality only after this admission succeeds on both sides.
"""
import argparse
import csv
import fnmatch
import gzip
import hashlib
import io
import json
import math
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


class AdmissionError(CompareError):
    """Provenance/input admission failure: invalid input (exit 2), never a scientific pass."""


HEX40_RE = re.compile(r"^[0-9a-f]{40}$")
HEX64_RE = re.compile(r"^[0-9a-f]{64}$")


def pattern_matches(rel, pattern):
    return fnmatch.fnmatch(rel, pattern) or fnmatch.fnmatch(rel, pattern.removeprefix("**/")) or Path(rel).match(pattern)


def volatile_token_ok(tok, sentinels):
    if tok in sentinels:
        return True
    try:
        return math.isfinite(float(tok))
    except ValueError:
        return False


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
    try:
        text = data.decode("utf-8")
    except UnicodeDecodeError as exc:
        raise CompareError(f"CSV is not valid UTF-8: {exc}") from exc
    try:
        reader = csv.reader(io.StringIO(text), delimiter=delimiter, strict=True)
        return [row for row in reader]
    except csv.Error as exc:
        raise CompareError(f"malformed CSV quoting: {exc}") from exc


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
        if not ref_rows or not cand_rows:
            raise CompareError(f"{rel}: empty CSV input (header row required on both sides)")
        header = ref_rows[0]
        if len(set(header)) != len(header):
            raise CompareError(f"{rel}: duplicate header column names {header}")
        ref_body, cand_body = ref_rows[1:], cand_rows[1:]
        if cand_rows[0] != header:
            out.append(f"{rel}: header mismatch expected={header} observed={cand_rows[0]}")
            return
        # Declared legacy adaptation (named file + column only): historical rows that
        # omit one empty field are aligned by inserting "" before the named column.
        # Any other width deviation still fails shape validation below.
        legacy_col = rule.get("legacy_insert_empty_before_column")
        if legacy_col:
            if legacy_col not in header:
                raise CompareError(f"{rel}: legacy_insert_empty_before_column {legacy_col!r} not in header {header}")
            insert_at = header.index(legacy_col)
            aligned = []
            for rows in (ref_rows, cand_rows):
                fixed = [rows[0]]
                for row in rows[1:]:
                    if len(row) == len(header) - 1:
                        row = row[:insert_at] + [""] + row[insert_at:]
                    fixed.append(row)
                aligned.append(fixed)
            ref_rows, cand_rows = aligned
            ref_body, cand_body = ref_rows[1:], cand_rows[1:]
        # Shape is validated on BOTH sides even when the malformed row is identical.
        for rows, side in ((ref_rows, side_ref), (cand_rows, side_cand)):
            for r_i, row in enumerate(rows):
                if len(row) != len(header):
                    raise CompareError(
                        f"{rel}: {side} row {r_i} has {len(row)} fields, header declares {len(header)}")
    volatile_idx = set()
    for name in rule.get("volatile_columns", []):
        if name not in header:
            if rule.get("volatile_columns_if_present"):
                continue
            raise CompareError(f"{rel}: declared volatile column {name!r} not in header {header}")
        volatile_idx.add(header.index(name))
    provenance_idx = set()
    for name in rule.get("provenance_columns", []):
        if name not in header:
            raise CompareError(f"{rel}: declared provenance column {name!r} not in header {header}")
        provenance_idx.add(header.index(name))
    if len(ref_body) != len(cand_body):
        if not rule.get("row_count_volatile"):
            out.append(f"{rel}: row count mismatch expected={len(ref_body)} observed={len(cand_body)}")
            for i in range(min(len(ref_body), len(cand_body))):
                if ref_body[i] != cand_body[i]:
                    out.append(f"{rel}: first differing row {i} expected={ref_body[i]} observed={cand_body[i]}")
                    break
            return
        # Declared telemetry: count may vary ONLY when every column is volatile telemetry.
        # Non-volatile columns must match exactly, which is impossible to prove across
        # different row counts, so reject instead of discarding scientific data.
        width = len(header)
        sentinels_rc = set(rule.get("volatile_sentinels", []))
        present_volatile = volatile_idx
        if any(i not in present_volatile for i in range(width)):
            out.append(f"{rel}: row_count_volatile requires every column to be declared volatile; "
                       f"non-volatile columns present in header {header}")
            return
        for rows, side in ((ref_body, side_ref), (cand_body, side_cand)):
            for r_i, row in enumerate(rows):
                if len(row) != width:
                    out.append(f"{rel}: {side} telemetry row {r_i} has {len(row)} fields, expected {width}")
                    return
                for c_i in volatile_idx:
                    if not volatile_token_ok(row[c_i], sentinels_rc):
                        out.append(f"{rel}: volatile column {header[c_i]!r} row {r_i} {side} "
                                   f"token {row[c_i]!r} is not finite numeric/sentinel")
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

    def selector_matches(cell):
        # Policy validation guarantees at least one selector; an absent suffix is NOT "".
        matched = []
        if "values" in row_filter:
            matched.append(cell in row_filter["values"])
        if "value_suffix" in row_filter:
            suffix = row_filter["value_suffix"]
            suffixes = suffix if isinstance(suffix, list) else [suffix]
            matched.append(any(cell.endswith(s) for s in suffixes))
        if "value_prefix" in row_filter:
            matched.append(cell.startswith(row_filter["value_prefix"]))
        if "values" in row_filter:
            return any(matched)  # documented union when exact values are declared
        return all(matched)

    def row_is_volatile(r_row, c_row):
        if filter_all:
            return True
        if filter_idx < 0:
            return True  # no row filter declared on this rule at all
        # Both sides must classify the row as volatile; a one-sided classifier
        # change cannot smuggle a deterministic row into the ignored class.
        return selector_matches(r_row[filter_idx]) and selector_matches(c_row[filter_idx])

    for r_i, (r_row, c_row) in enumerate(zip(ref_body, cand_body)):
        row_volatile = volatile_idx if row_is_volatile(r_row, c_row) else set()
        if len(r_row) != len(c_row):
            out.append(f"{rel}: row {r_i} column count mismatch expected={len(r_row)} observed={len(c_row)}")
            return
        for c_i, (rv, cv) in enumerate(zip(r_row, c_row)):
            if c_i in provenance_idx:
                continue  # admitted separately per side before comparison (see compare_trees)
            if c_i in row_volatile:
                # Volatile cells are typed-validated on BOTH sides even when equal:
                # finite numeric (NaN/Inf rejected) or a declared sentinel.
                for label, tok in ((side_ref, rv), (side_cand, cv)):
                    if not volatile_token_ok(tok, sentinels):
                        out.append(f"{rel}: volatile column {header[c_i]!r} row {r_i} {label} token {tok!r} is not finite numeric/sentinel")
                        return
                continue
            if rv == cv:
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


SUPPORTED_TYPES = {"csv", "tsv", "json", "jsonl", "text", "properties", "gzip", "gzip-csv", "png", "exact"}
ALLOWED_TOP_KEYS = {"files", "volatile_json_paths", "volatile_text_patterns", "volatile_property_keys",
                    "provenance_admission"}
ALLOWED_RULE_KEYS = {"pattern", "type", "inner", "header", "columns", "volatile_columns", "volatile_sentinels",
                     "volatile_columns_if_present", "volatile_row_filter", "row_count_volatile",
                     "join_middle_column", "optional_property_keys", "optional", "provenance_columns",
                     "legacy_insert_empty_before_column"}
ALLOWED_FILTER_KEYS = {"column", "values", "value_suffix", "value_prefix", "mode"}
ALLOWED_JOIN_KEYS = {"column", "trailing_columns"}
ALLOWED_ADMISSION_KEYS = {"file_pattern", "revision_column", "legacy_fingerprint_column",
                          "sidecar_pattern", "sidecar_required_sides"}


def _str_list(value):
    return isinstance(value, list) and all(isinstance(v, str) for v in value)


def canonical_manifest_digest(files):
    """Recompute the v2 source-manifest digest (must match ReplayProvenance.kt framing)."""
    digest = hashlib.sha256()
    for entry in sorted(files, key=lambda e: e["path"].encode("utf-8")):
        digest.update(entry["path"].encode("utf-8"))
        digest.update(b"\x00")
        digest.update(str(entry["size"]).encode("ascii"))
        digest.update(b"\x00")
        digest.update(bytes.fromhex(entry["sha256"]))
        digest.update(b"\n")
    return digest.hexdigest()


def validate_checkpoint_provenance(ref_data, cand_data, adm, expected, rel):
    """Per-side expected-revision admission: checked even when both sides agree."""
    rev_col = adm["revision_column"]
    legacy_col = adm.get("legacy_fingerprint_column")
    for side, data in (("reference", ref_data), ("candidate", cand_data)):
        want = expected.get(f"{side}_revision")
        if not want or not HEX40_RE.match(want):
            raise AdmissionError(f"{rel}: no valid expected {side} revision supplied on the CLI")
        try:
            rows = read_csv_rows(data)
        except CompareError as exc:
            raise AdmissionError(f"{rel}: {side} checkpoints unparsable: {exc}") from exc
        if not rows or rev_col not in rows[0]:
            raise AdmissionError(f"{rel}: {side} checkpoints missing revision column {rev_col!r}")
        header = rows[0]
        rev_idx = header.index(rev_col)
        legacy_idx = header.index(legacy_col) if legacy_col and legacy_col in header else -1
        if legacy_col and legacy_idx < 0:
            raise AdmissionError(f"{rel}: {side} checkpoints missing legacy fingerprint column {legacy_col!r}")
        body = rows[1:]
        if not body:
            raise AdmissionError(f"{rel}: {side} checkpoints contain no transfer rows")
        for r_i, row in enumerate(body):
            if len(row) != len(header):
                raise AdmissionError(f"{rel}: {side} row {r_i} has {len(row)} fields, header declares {len(header)}")
            if row[rev_idx] != want:
                raise AdmissionError(
                    f"{rel}: {side} source_revision {row[rev_idx]!r} != expected {want!r} (row {r_i})")
            if legacy_idx >= 0 and not HEX64_RE.match(row[legacy_idx]):
                raise AdmissionError(
                    f"{rel}: {side} legacy fingerprint {row[legacy_idx]!r} is not a SHA-256 digest (row {r_i})")


def validate_sidecar(data, side, expected, rel):
    """Validate one replay-source-identity-v2 sidecar against CLI-pinned expectations."""
    try:
        obj = json.loads(data.decode("utf-8"), object_pairs_hook=reject_duplicate_keys)
    except (UnicodeDecodeError, json.JSONDecodeError, CompareError) as exc:
        raise AdmissionError(f"{rel}: {side} sidecar invalid JSON: {exc}") from exc
    if not isinstance(obj, dict):
        raise AdmissionError(f"{rel}: {side} sidecar is not a JSON object")
    if obj.get("schema") != "replay-source-identity-v2" or obj.get("schema_version") != 2:
        raise AdmissionError(f"{rel}: {side} sidecar schema is not replay-source-identity-v2")
    want_rev = expected.get(f"{side}_revision")
    if obj.get("commit") != want_rev:
        raise AdmissionError(f"{rel}: {side} sidecar commit {obj.get('commit')!r} != expected {want_rev!r}")
    want_tree = expected.get(f"{side}_tree")
    if want_tree and obj.get("tree") != want_tree:
        raise AdmissionError(f"{rel}: {side} sidecar tree {obj.get('tree')!r} != expected {want_tree!r}")
    if not (isinstance(obj.get("tree"), str) and HEX40_RE.match(obj["tree"])):
        raise AdmissionError(f"{rel}: {side} sidecar tree is not a 40-hex Git tree id")
    if obj.get("clean") is not True or obj.get("source_identity_status") != "CLEAN_VERIFIED":
        raise AdmissionError(f"{rel}: {side} sidecar is not a clean verified source identity")
    files = obj.get("files")
    if not isinstance(files, list) or obj.get("file_count") != len(files):
        raise AdmissionError(f"{rel}: {side} sidecar file_count does not match embedded file list")
    seen = set()
    for entry in files:
        if not isinstance(entry, dict) or set(entry) != {"path", "size", "sha256"}:
            raise AdmissionError(f"{rel}: {side} sidecar file entry malformed: {entry!r}")
        path, size, fsha = entry["path"], entry["size"], entry["sha256"]
        if (not isinstance(path, str) or not path or path.startswith("/") or "\\" in path
                or ".." in Path(path).parts or path in seen
                or not isinstance(size, int) or isinstance(size, bool) or size < 0
                or not isinstance(fsha, str) or not HEX64_RE.match(fsha)):
            raise AdmissionError(f"{rel}: {side} sidecar file entry malformed: {entry!r}")
        seen.add(path)
    if [e["path"] for e in files] != sorted((e["path"] for e in files), key=lambda p: p.encode("utf-8")):
        raise AdmissionError(f"{rel}: {side} sidecar files are not in canonical sorted order")
    recomputed = canonical_manifest_digest(files)
    if obj.get("source_manifest_sha256") != recomputed:
        raise AdmissionError(f"{rel}: {side} sidecar manifest digest self-inconsistent")
    want_manifest = expected.get(f"{side}_source_manifest_sha256")
    if want_manifest and want_manifest != recomputed:
        raise AdmissionError(f"{rel}: {side} sidecar manifest {recomputed!r} != expected {want_manifest!r}")


def validate_policy(policy):
    if not isinstance(policy, dict) or not policy.get("files"):
        raise CompareError("policy must declare a non-empty 'files' list (fail-closed)")
    unknown_top = set(policy) - ALLOWED_TOP_KEYS
    if unknown_top:
        raise CompareError(f"policy has unknown top-level keys: {sorted(unknown_top)}")
    for key in ("volatile_json_paths", "volatile_text_patterns", "volatile_property_keys"):
        if key in policy and not _str_list(policy[key]):
            raise CompareError(f"policy {key!r} must be a list of strings")
    for pat in policy.get("volatile_text_patterns", []):
        try:
            re.compile(pat)
        except re.error as exc:
            raise CompareError(f"policy volatile_text_patterns invalid regex {pat!r}: {exc}") from exc
    adm = policy.get("provenance_admission")
    if adm is not None:
        if not isinstance(adm, dict) or set(adm) - ALLOWED_ADMISSION_KEYS:
            raise CompareError(f"policy provenance_admission malformed or has unknown keys: {adm!r}")
        if not isinstance(adm.get("file_pattern"), str) or not adm["file_pattern"] \
                or not isinstance(adm.get("revision_column"), str) or not adm["revision_column"]:
            raise CompareError("policy provenance_admission requires file_pattern and revision_column")
        for key in ("legacy_fingerprint_column", "sidecar_pattern"):
            if key in adm and (not isinstance(adm[key], str) or not adm[key]):
                raise CompareError(f"policy provenance_admission {key!r} must be a non-empty string")
        required = adm.get("sidecar_required_sides", [])
        if not _str_list(required) or any(s not in ("reference", "candidate") for s in required) \
                or len(set(required)) != len(required):
            raise CompareError("policy provenance_admission sidecar_required_sides must be unique reference/candidate names")
    if not isinstance(policy["files"], list):
        raise CompareError("policy 'files' must be a list")
    for rule in policy["files"]:
        if not isinstance(rule, dict) or "pattern" not in rule or "type" not in rule:
            raise CompareError(f"policy rule missing pattern/type: {rule}")
        unknown = set(rule) - ALLOWED_RULE_KEYS
        if unknown:
            raise CompareError(f"policy rule for {rule.get('pattern')!r} has unknown keys: {sorted(unknown)}")
        if not isinstance(rule["pattern"], str) or not rule["pattern"]:
            raise CompareError(f"policy rule pattern must be a non-empty string: {rule!r}")
        if rule["type"] not in SUPPORTED_TYPES:
            raise CompareError(f"policy rule for {rule['pattern']!r} has unsupported type {rule['type']!r}")
        if "inner" in rule and rule["inner"] not in SUPPORTED_TYPES:
            raise CompareError(f"policy rule for {rule['pattern']!r} has unsupported inner type {rule['inner']!r}")
        for key in ("volatile_columns", "volatile_sentinels", "optional_property_keys", "provenance_columns"):
            if key in rule and not _str_list(rule[key]):
                raise CompareError(f"policy rule for {rule['pattern']!r}: {key!r} must be a list of strings")
        for key in ("header", "volatile_columns_if_present", "row_count_volatile", "optional"):
            if key in rule and not isinstance(rule[key], bool):
                raise CompareError(f"policy rule for {rule['pattern']!r}: {key!r} must be a boolean")
        if "legacy_insert_empty_before_column" in rule and (
                not isinstance(rule["legacy_insert_empty_before_column"], str)
                or not rule["legacy_insert_empty_before_column"]):
            raise CompareError(f"policy rule for {rule['pattern']!r}: legacy_insert_empty_before_column must be a non-empty string")
        if "columns" in rule and (not _str_list(rule["columns"]) or not rule["columns"]
                                  or len(set(rule["columns"])) != len(rule["columns"])):
            raise CompareError(f"policy rule for {rule['pattern']!r}: 'columns' must be unique non-empty strings")
        if rule.get("header") is False and "columns" not in rule:
            raise CompareError(f"policy rule for {rule['pattern']!r}: headerless CSV requires declared 'columns'")
        joiner = rule.get("join_middle_column")
        if joiner is not None:
            if not isinstance(joiner, dict) or set(joiner) - ALLOWED_JOIN_KEYS \
                    or not isinstance(joiner.get("column"), str) or not joiner["column"] \
                    or not isinstance(joiner.get("trailing_columns", 1), int) \
                    or isinstance(joiner.get("trailing_columns", 1), bool) or joiner.get("trailing_columns", 1) < 0:
                raise CompareError(f"policy rule for {rule['pattern']!r}: join_middle_column malformed")
        filt = rule.get("volatile_row_filter")
        if filt is not None:
            if not isinstance(filt, dict) or set(filt) - ALLOWED_FILTER_KEYS:
                raise CompareError(f"policy rule for {rule['pattern']!r}: volatile_row_filter malformed/unknown keys")
            if filt.get("mode") is not None and filt["mode"] != "all":
                raise CompareError(f"policy rule for {rule['pattern']!r}: volatile_row_filter mode must be 'all'")
            has_selector = any(k in filt for k in ("values", "value_suffix", "value_prefix"))
            if filt.get("mode") != "all" and not has_selector:
                raise CompareError(
                    f"policy rule for {rule['pattern']!r}: volatile_row_filter needs values/value_suffix/value_prefix or mode=all")
            if filt.get("mode") != "all":
                col = filt.get("column")
                cols_ok = (isinstance(col, str) and col) or (_str_list(col) and col and all(col))
                if not cols_ok:
                    raise CompareError(f"policy rule for {rule['pattern']!r}: volatile_row_filter requires a column selector")
            if "values" in filt and (not _str_list(filt["values"]) or not filt["values"]):
                raise CompareError(f"policy rule for {rule['pattern']!r}: volatile_row_filter values must be non-empty strings")
            if "value_suffix" in filt:
                suffixes = filt["value_suffix"] if isinstance(filt["value_suffix"], list) else [filt["value_suffix"]]
                if not suffixes or not all(isinstance(s, str) and s for s in suffixes):
                    raise CompareError(f"policy rule for {rule['pattern']!r}: volatile_row_filter value_suffix must be non-empty")
            if "value_prefix" in filt and (not isinstance(filt["value_prefix"], str) or not filt["value_prefix"]):
                raise CompareError(f"policy rule for {rule['pattern']!r}: volatile_row_filter value_prefix must be non-empty")
    declared_volatile = set(policy.get("volatile_json_paths", [])) | set(policy.get("volatile_property_keys", []))
    return declared_volatile


def compare_trees(ref_root: Path, cand_root: Path, policy, expected=None):
    validate_policy(policy)
    expected = expected or {}
    adm = policy.get("provenance_admission")
    if adm:
        for side in ("reference", "candidate"):
            want = expected.get(f"{side}_revision")
            if not want or not HEX40_RE.match(want):
                raise AdmissionError(
                    f"provenance admission requires a valid expected {side} revision on the CLI")
    ref_inv = inventory(ref_root)
    cand_inv = inventory(cand_root)
    if not ref_inv and not cand_inv:
        raise CompareError("both input trees are empty")
    sidecar_pattern = adm.get("sidecar_pattern") if adm else None
    # Required-sidecar enforcement happens at the checkpoint file itself (below), so
    # mini fixtures for other artifact kinds report their own malformation first.
    diffs = []
    optional_absent = []
    ref_only = sorted(set(ref_inv) - set(cand_inv))
    cand_only = sorted(set(cand_inv) - set(ref_inv))
    # A rule may declare "optional": true for a versioned evidence-only file that a
    # legacy side legitimately does not emit. Absence on one side is then classified,
    # not silently ignored: it is recorded in optional_absent and, when present, the
    # file is still fully validated. Ordinary scientific files remain mandatory.
    for rel in ref_only:
        rule = match_rule(rel, policy["files"])
        if rule is not None and rule.get("optional"):
            optional_absent.append(f"{rel}: present only in reference (declared optional)")
        else:
            diffs.append(f"{rel}: missing in candidate")
    for rel in cand_only:
        rule = match_rule(rel, policy["files"])
        if rule is not None and rule.get("optional"):
            optional_absent.append(f"{rel}: present only in candidate (declared optional)")
        else:
            diffs.append(f"{rel}: unexpected in candidate")
    sidecars_validated = []
    for rel in sorted(set(ref_inv) & set(cand_inv)):
        rule = match_rule(rel, policy["files"])
        if rule is None:
            diffs.append(f"{rel}: no policy rule matches (unknown artifact, fail-closed)")
            continue
        ref_data = (ref_root / rel).read_bytes()
        cand_data = (cand_root / rel).read_bytes()
        try:
            if adm and pattern_matches(rel, adm["file_pattern"]):
                validate_checkpoint_provenance(ref_data, cand_data, adm, expected, rel)
                if sidecar_pattern:
                    for side in adm.get("sidecar_required_sides", []):
                        inv = ref_inv if side == "reference" else cand_inv
                        if not any(pattern_matches(r, sidecar_pattern) for r in inv):
                            raise AdmissionError(
                                f"{rel}: {side} tree lacks required source-identity sidecar "
                                f"matching {sidecar_pattern!r}")
            if adm and sidecar_pattern and pattern_matches(rel, sidecar_pattern):
                validate_sidecar(ref_data, "reference", expected, rel)
                validate_sidecar(cand_data, "candidate", expected, rel)
                sidecars_validated.append(rel)
                continue  # evidence-only identity: admitted per side, not scientific equality
            compare_by_type(rel, ref_data, cand_data, rule, diffs, policy)
        except AdmissionError:
            raise
        except CompareError as exc:
            diffs.append(f"{rel}: {exc}")
        except UnicodeDecodeError as exc:
            diffs.append(f"{rel}: undecodable text: {exc}")
    # Optional sidecars present on one side only still require admission for that side.
    if adm and sidecar_pattern:
        for rel in sorted(set(ref_inv) ^ set(cand_inv)):
            if pattern_matches(rel, sidecar_pattern):
                if rel in ref_inv:
                    validate_sidecar((ref_root / rel).read_bytes(), "reference", expected, rel)
                if rel in cand_inv:
                    validate_sidecar((cand_root / rel).read_bytes(), "candidate", expected, rel)
                sidecars_validated.append(rel)
    result = {"reference_files": ref_inv, "candidate_files": cand_inv, "differences": diffs,
              "optional_absent": optional_absent, "sidecars_validated": sorted(set(sidecars_validated))}
    if adm:
        result["provenance_admission"] = {
            "status": "PASS",
            "reference_revision": expected.get("reference_revision"),
            "candidate_revision": expected.get("candidate_revision"),
            "reference_tree": expected.get("reference_tree"),
            "candidate_tree": expected.get("candidate_tree"),
            "reference_source_manifest_sha256": expected.get("reference_source_manifest_sha256"),
            "candidate_source_manifest_sha256": expected.get("candidate_source_manifest_sha256"),
        }
    return result


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--reference", required=True)
    parser.add_argument("--candidate", required=True)
    parser.add_argument("--policy", required=True)
    parser.add_argument("--out")
    parser.add_argument("--expected-reference-revision")
    parser.add_argument("--expected-candidate-revision")
    parser.add_argument("--expected-reference-tree")
    parser.add_argument("--expected-candidate-tree")
    parser.add_argument("--expected-reference-source-manifest-sha256")
    parser.add_argument("--expected-candidate-source-manifest-sha256")
    args = parser.parse_args(argv)
    expected = {
        "reference_revision": args.expected_reference_revision,
        "candidate_revision": args.expected_candidate_revision,
        "reference_tree": args.expected_reference_tree,
        "candidate_tree": args.expected_candidate_tree,
        "reference_source_manifest_sha256": args.expected_reference_source_manifest_sha256,
        "candidate_source_manifest_sha256": args.expected_candidate_source_manifest_sha256,
    }
    try:
        policy_bytes = Path(args.policy).read_bytes()
        policy = json.loads(policy_bytes.decode("utf-8"), object_pairs_hook=reject_duplicate_keys)
        result = compare_trees(Path(args.reference), Path(args.candidate), policy, expected)
        result["policy_sha256"] = sha256(policy_bytes)
    except (CompareError, OSError, UnicodeDecodeError, json.JSONDecodeError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        if args.out:
            try:
                Path(args.out).unlink(missing_ok=True)  # never leave a stale receipt after failure
            except OSError:
                pass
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
