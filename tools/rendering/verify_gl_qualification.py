#!/usr/bin/env python3
"""Strict verification of GL runtime qualification reports.

The tool validates each report independently against a versioned plan that is
derived from the qualification harness and its ownership contract, never from a
report. It keeps four claims separate:

    REPORT_VALID          both reports satisfy the schema and the event storyline
    IMAGE_BYTES_VERIFIED  every PNG matches its reported size and SHA-256 (full mode)
    PIXELS_EQUIVALENT     deterministic captures decode to identical RGBA (full mode)
    LIFECYCLE_VERIFIED    shutdown/dispose ownership facts are complete and ordered

Exit codes: 0 = the declared mode succeeded, 1 = valid reports that differ,
2 = invalid input (schema, plan, storyline, corrupted image, stale receipt).

The receipt is written atomically and binds the plan digest, both input digests,
the tool digest, the mode and the declared revisions. A receipt is never left
with an old PASS after a later error: every run with --receipt rewrites it.
"""

import argparse
import hashlib
import json
import os
import re
import struct
import sys
import tempfile
import zlib
from pathlib import Path

TOOL_VERSION = "1"
SCHEMA_REPORT = "gl-runtime-qualification/1"
SCHEMA_RECEIPT = "gl-qualification-receipt/1"
HEX64 = re.compile(r"^[0-9a-f]{64}$")
SAMPLES = re.compile(r"^[0-9a-f]{8}(\|[0-9a-f]{8}){4}$")
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"

REPORT_KEYS = {"schema", "failed", "window", "gl", "glErrors", "captures", "events"}
WINDOW_KEYS = {"width", "height", "backBufferWidth", "backBufferHeight"}
GL_KEYS = {"vendor", "renderer", "version"}
CAPTURE_KEYS = {"id", "width", "height", "pngSha256", "deterministic", "colorSamples"}
EVENT_KEYS = {"frame", "event", "detail"}

REPORT_VALID = "REPORT_VALID"
IMAGE_BYTES_VERIFIED = "IMAGE_BYTES_VERIFIED"
PIXELS_EQUIVALENT = "PIXELS_EQUIVALENT"
LIFECYCLE_VERIFIED = "LIFECYCLE_VERIFIED"


class InvalidInput(Exception):
    """The input cannot be qualified; this is never a PASS."""


# --------------------------------------------------------------------------- JSON


def _no_duplicate_keys(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise InvalidInput(f"duplicate JSON key: {key}")
        result[key] = value
    return result


def _reject_constant(value):
    raise InvalidInput(f"non-finite JSON constant: {value}")


def load_json(path):
    """Reads strict JSON: UTF-8 only, no duplicate keys, no NaN/Infinity."""
    try:
        text = Path(path).read_text(encoding="utf-8")
    except (OSError, UnicodeDecodeError) as failure:
        raise InvalidInput(f"cannot read {path}: {failure}") from failure
    try:
        return json.loads(text, object_pairs_hook=_no_duplicate_keys, parse_constant=_reject_constant)
    except json.JSONDecodeError as failure:
        raise InvalidInput(f"malformed JSON in {path}: {failure}") from failure


def canonical(value):
    return json.dumps(value, sort_keys=True, separators=(",", ":"), ensure_ascii=False)


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


# --------------------------------------------------------------------- schema


def _exact_keys(value, keys, where):
    if not isinstance(value, dict):
        raise InvalidInput(f"{where}: expected an object")
    actual = set(value)
    if actual != keys:
        raise InvalidInput(f"{where}: keys {sorted(actual)} != required {sorted(keys)}")


def _bool(value, where):
    if type(value) is not bool:
        raise InvalidInput(f"{where}: expected a JSON boolean, got {type(value).__name__} {value!r}")
    return value


def _int(value, where, minimum=0):
    if type(value) is not int or value < minimum:
        raise InvalidInput(f"{where}: expected an integer >= {minimum}, got {value!r}")
    return value


def _str(value, where, pattern=None, nonempty=True):
    if not isinstance(value, str) or (nonempty and not value):
        raise InvalidInput(f"{where}: expected a non-empty string, got {value!r}")
    if pattern is not None and not pattern.match(value):
        raise InvalidInput(f"{where}: {value!r} does not match {pattern.pattern}")
    return value


def _list(value, where):
    if not isinstance(value, list):
        raise InvalidInput(f"{where}: expected an array")
    return value


# ----------------------------------------------------------------------- plan


def load_plan(path):
    """Loads the pinned plan and refuses it unless the sidecar digest matches."""
    path = Path(path)
    plan = load_json(path)
    if not isinstance(plan, dict) or plan.get("schema") != "gl-qualification-plan/1":
        raise InvalidInput(f"{path}: not a gl-qualification-plan/1 document")
    sidecar = path.with_suffix(path.suffix + ".sha256")
    if not sidecar.exists():
        raise InvalidInput(f"{path}: missing pinned digest sidecar {sidecar.name}")
    expected = sidecar.read_text(encoding="utf-8").split()[0].strip()
    actual = sha256_file(path)
    if expected != actual:
        raise InvalidInput(f"{path}: plan digest {actual} != pinned {expected}")
    _validate_plan(plan, path)
    return plan


def _validate_plan(plan, where):
    _str(plan.get("planId"), f"{where}.planId")
    source = plan.get("source")
    if not isinstance(source, dict):
        raise InvalidInput(f"{where}.source: expected an object")
    for key in ("harness", "contract", "reportSchema"):
        _str(source.get(key), f"{where}.source.{key}")
    if source["reportSchema"] != SCHEMA_REPORT:
        raise InvalidInput(f"{where}.source.reportSchema: unsupported {source['reportSchema']}")
    window = plan.get("window")
    if not isinstance(window, dict):
        raise InvalidInput(f"{where}.window: expected an object")
    for name in ("initial", "resized"):
        size = window.get(name)
        _exact_keys(size, {"width", "height"}, f"{where}.window.{name}")
        _int(size["width"], f"{where}.window.{name}.width", 1)
        _int(size["height"], f"{where}.window.{name}.height", 1)
    captures = _list(plan.get("captures"), f"{where}.captures")
    if not captures:
        raise InvalidInput(f"{where}.captures: an empty plan cannot qualify anything")
    seen = set()
    for index, capture in enumerate(captures):
        _exact_keys(capture, {"id", "frame", "width", "height", "deterministic", "compare"},
                    f"{where}.captures[{index}]")
        capture_id = _str(capture["id"], f"{where}.captures[{index}].id")
        if capture_id in seen:
            raise InvalidInput(f"{where}.captures: duplicate id {capture_id}")
        seen.add(capture_id)
        _int(capture["frame"], f"{where}.captures[{index}].frame")
        _int(capture["width"], f"{where}.captures[{index}].width", 1)
        _int(capture["height"], f"{where}.captures[{index}].height", 1)
        _bool(capture["deterministic"], f"{where}.captures[{index}].deterministic")
        _bool(capture["compare"], f"{where}.captures[{index}].compare")
        if capture["compare"] and not capture["deterministic"]:
            raise InvalidInput(f"{where}.captures[{index}]: a nondeterministic capture cannot be compared")
    excluded = [capture["id"] for capture in captures if not capture["compare"]]
    if len(excluded) > 1:
        raise InvalidInput(f"{where}.captures: only one capture may be excluded from pixel comparison, got {excluded}")
    seed = plan.get("seedInput")
    if not isinstance(seed, dict):
        raise InvalidInput(f"{where}.seedInput: expected an object")
    _int(seed.get("capLength"), f"{where}.seedInput.capLength", 1)
    _str(seed.get("capPrefix"), f"{where}.seedInput.capPrefix")
    _str(seed.get("typedForFirstWorld"), f"{where}.seedInput.typedForFirstWorld")
    _str(seed.get("typedForSecondWorld"), f"{where}.seedInput.typedForSecondWorld", nonempty=False)
    fields = seed.get("dialogFieldAt")
    if not isinstance(fields, dict):
        raise InvalidInput(f"{where}.seedInput.dialogFieldAt: expected an object")
    for capture_id, text in fields.items():
        if capture_id not in seen:
            raise InvalidInput(f"{where}.seedInput.dialogFieldAt: unknown capture {capture_id}")
        _str(text, f"{where}.seedInput.dialogFieldAt.{capture_id}", nonempty=False)
    _int(seed.get("backspacesToClearCappedField"), f"{where}.seedInput.backspacesToClearCappedField", 1)
    inputs = plan.get("input")
    if not isinstance(inputs, dict):
        raise InvalidInput(f"{where}.input: expected an object")
    for key in ("rightClickFrame", "firstEnterFrame", "firstStartFrame", "dragFrame", "resizeFrame",
                "returnEscapeFrame", "reopenClickFrame", "secondStartFrame", "secondEscapeFrame", "shutdownFrame"):
        _int(inputs.get(key), f"{where}.input.{key}")
    lifecycle = plan.get("lifecycle")
    if not isinstance(lifecycle, dict):
        raise InvalidInput(f"{where}.lifecycle: expected an object")
    handles = _list(lifecycle.get("handles"), f"{where}.lifecycle.handles")
    if not handles:
        raise InvalidInput(f"{where}.lifecycle.handles: expected at least one handle")
    for handle in handles:
        _str(handle, f"{where}.lifecycle.handles[]")
    _bool(lifecycle.get("pixmapDisposed"), f"{where}.lifecycle.pixmapDisposed")


# --------------------------------------------------------------------- report


def validate_report(report, side, plan):
    """Validates one report against the plan; returns normalized captures."""
    where = side
    _exact_keys(report, REPORT_KEYS, where)
    if report["schema"] != SCHEMA_REPORT:
        raise InvalidInput(f"{where}.schema: {report['schema']!r} != {SCHEMA_REPORT!r}")
    if _bool(report["failed"], f"{where}.failed"):
        raise InvalidInput(f"{where}.failed: a failed run cannot be qualified")
    window = report["window"]
    _exact_keys(window, WINDOW_KEYS, f"{where}.window")
    for key in WINDOW_KEYS:
        _int(window[key], f"{where}.window.{key}", 1)
    gl = report["gl"]
    _exact_keys(gl, GL_KEYS, f"{where}.gl")
    for key in GL_KEYS:
        _str(gl[key], f"{where}.gl.{key}")
    if not isinstance(report["glErrors"], list):
        raise InvalidInput(f"{where}.glErrors: expected an array")
    if report["glErrors"]:
        raise InvalidInput(f"{where}.glErrors: a run with GL errors cannot be qualified: {report['glErrors']}")

    captures = _list(report["captures"], f"{where}.captures")
    expected = plan["captures"]
    if len(captures) != len(expected):
        raise InvalidInput(f"{where}.captures: {len(captures)} captures != planned {len(expected)}")
    normalized = []
    seen = set()
    for index, capture in enumerate(captures):
        _exact_keys(capture, CAPTURE_KEYS, f"{where}.captures[{index}]")
        capture_id = _str(capture["id"], f"{where}.captures[{index}].id")
        if capture_id in seen:
            raise InvalidInput(f"{where}.captures: duplicate id {capture_id}")
        seen.add(capture_id)
        if capture_id != expected[index]["id"]:
            unknown = capture_id not in {entry["id"] for entry in expected}
            raise InvalidInput(
                f"{where}.captures[{index}]: {'unknown id' if unknown else 'out of order'} {capture_id}, "
                f"planned {expected[index]['id']}")
        planned = expected[index]
        _int(capture["width"], f"{where}.{capture_id}.width", 1)
        _int(capture["height"], f"{where}.{capture_id}.height", 1)
        if (capture["width"], capture["height"]) != (planned["width"], planned["height"]):
            raise InvalidInput(
                f"{where}.{capture_id}: size {capture['width']}x{capture['height']} != "
                f"planned {planned['width']}x{planned['height']}")
        _str(capture["pngSha256"], f"{where}.{capture_id}.pngSha256", HEX64)
        _bool(capture["deterministic"], f"{where}.{capture_id}.deterministic")
        if capture["deterministic"] != planned["deterministic"]:
            raise InvalidInput(
                f"{where}.{capture_id}: deterministic={capture['deterministic']} != planned {planned['deterministic']}")
        _str(capture["colorSamples"], f"{where}.{capture_id}.colorSamples", SAMPLES)
        normalized.append(capture)

    events = _list(report["events"], f"{where}.events")
    for index, event in enumerate(events):
        _exact_keys(event, EVENT_KEYS, f"{where}.events[{index}]")
        _int(event["frame"], f"{where}.events[{index}].frame")
        _str(event["event"], f"{where}.events[{index}].event")
        _str(event["detail"], f"{where}.events[{index}].detail", nonempty=False)

    _validate_event_storyline(report, normalized, plan)
    return normalized


_DETAIL = re.compile(r"([A-Za-z][A-Za-z0-9]*)=([^\s]*)")


def detail_fields(detail):
    return dict(_DETAIL.findall(detail))


def _key_of(detail):
    fields = detail_fields(detail)
    return fields.get("key"), fields.get("char"), fields.get("handled")


def _validate_event_storyline(report, captures, plan):
    events = report["events"]
    inputs = plan["input"]
    seed_plan = plan["seedInput"]

    frames = [event["frame"] for event in events]
    if frames != sorted(frames):
        raise InvalidInput(f"events: frames are not non-decreasing: {frames}")

    # Anchors: named events that must occur in this order with these facts.
    anchors = [
        ("create", 0, ["screen=MenuScreen", "glError=0"]),
        ("resize", 0, [f"width={plan['window']['initial']['width']} height={plan['window']['initial']['height']}"]),
        ("rightClick", inputs["rightClickFrame"], ["accepted=false", "dialog=false"]),
        ("keyDown", inputs["firstEnterFrame"], ["key=66 handled=true"]),
        ("drag", inputs["dragFrame"], []),
        ("resize", inputs["resizeFrame"],
         [f"width={plan['window']['resized']['width']} height={plan['window']['resized']['height']}"]),
        ("invalidResize", None, []),
        ("click", inputs["reopenClickFrame"], ["down=true", "up=true"]),
        ("keyDown", inputs["secondEscapeFrame"], ["key=111 handled=true"]),
        ("shutdown", inputs["shutdownFrame"], ["screen=MenuScreen"]),
    ]
    position = 0
    for name, frame, required in anchors:
        found = None
        for index in range(position, len(events)):
            event = events[index]
            if event["event"] != name:
                continue
            if frame is not None and event["frame"] != frame:
                continue
            if all(text in event["detail"] for text in required):
                found = index
                break
        if found is None:
            raise InvalidInput(f"events: required anchor {name} frame={frame} contains {required} was not found in order")
        position = found + 1
        if name == "drag":
            fields = detail_fields(events[found]["detail"])
            for key in ("cameraBefore", "cameraAfter", "zoomBefore", "zoomAfter"):
                if key not in fields:
                    raise InvalidInput(f"events.drag: missing {key}")
            if fields["cameraBefore"] == fields["cameraAfter"] and fields["zoomBefore"] == fields["zoomAfter"]:
                raise InvalidInput("events.drag: neither the camera nor the zoom changed")
        if name == "invalidResize":
            fields = detail_fields(events[found]["detail"])
            if "bounds" not in fields or fields.get("bounds") != fields.get("after"):
                raise InvalidInput(f"events.invalidResize: invalid sizes must be a no-op: {events[found]['detail']}")

    # Capture events must agree with the capture list field by field.
    capture_events = [event for event in events if event["event"] == "capture"]
    if len(capture_events) != len(captures):
        raise InvalidInput(f"events: {len(capture_events)} capture events != {len(captures)} captures")
    for index, (event, capture) in enumerate(zip(capture_events, captures)):
        fields = detail_fields(event["detail"])
        expected = {
            "id": capture["id"],
            "size": f"{capture['width']}x{capture['height']}",
            "pngSha256": capture["pngSha256"],
            "deterministic": "true" if capture["deterministic"] else "false",
            "samples": capture["colorSamples"],
        }
        for key, value in expected.items():
            if fields.get(key) != value:
                raise InvalidInput(f"events.capture[{index}]: {key}={fields.get(key)!r} != capture {value!r}")
        if event["frame"] != plan["captures"][index]["frame"]:
            raise InvalidInput(
                f"events.capture[{index}]: frame {event['frame']} != planned {plan['captures'][index]['frame']}")

    # Seed dialog state machine reconstructed from the real input events.
    dialog_open = False
    text = ""
    max_length = 0
    capped_value = None
    clearing_backspaces = None
    capped_runs = []
    submissions = []
    captured_field = {}
    for event in events:
        name = event["event"]
        detail = event["detail"]
        if name == "capture":
            capture_id = detail_fields(detail).get("id")
            if capture_id in seed_plan["dialogFieldAt"]:
                captured_field[capture_id] = text
        elif name == "keyDown":
            key, _, _ = _key_of(detail)
            if key == "66":
                if dialog_open:
                    submissions.append((event["frame"], text))
                    dialog_open = False
                    text = ""
                else:
                    dialog_open = True
                    text = ""
            elif key == "111":
                dialog_open = False
            elif key == "67" and dialog_open:
                text = text[:-1]
                if capped_value is not None:
                    clearing_backspaces = (clearing_backspaces or 0) + 1
                    if text == "":
                        capped_runs.append({"value": capped_value, "backspaces": clearing_backspaces})
                        capped_value, clearing_backspaces = None, None
        elif name == "click":
            fields = detail_fields(detail)
            if fields.get("down") == "true":
                dialog_open = True
                text = ""
        elif name == "keyTyped":
            _, char, _ = _key_of(detail)
            if dialog_open and char and char.isdigit() and len(text) < seed_plan["capLength"]:
                text += char
                if len(text) > max_length:
                    max_length = len(text)
                    if max_length == seed_plan["capLength"]:
                        capped_value = text
    for capture_id, expected_text in seed_plan["dialogFieldAt"].items():
        if captured_field.get(capture_id) != expected_text:
            raise InvalidInput(
                f"seed input at {capture_id}: {captured_field.get(capture_id)!r} != planned {expected_text!r}")
    if max_length != seed_plan["capLength"]:
        raise InvalidInput(f"seed input never reached the {seed_plan['capLength']}-character cap (max {max_length})")
    first = [text for frame, text in submissions if frame == inputs["firstStartFrame"]]
    if first != [seed_plan["typedForFirstWorld"]]:
        raise InvalidInput(f"seed submitted for the first world: {first} != {[seed_plan['typedForFirstWorld']]}")
    second = [text for frame, text in submissions if frame == inputs["secondStartFrame"]]
    if second != [seed_plan["typedForSecondWorld"]]:
        raise InvalidInput(f"seed submitted for the second world: {second} != {[seed_plan['typedForSecondWorld']]}")
    if capped_runs and capped_runs[0]["value"] and not capped_runs[0]["value"].startswith(seed_plan["capPrefix"]):
        raise InvalidInput(f"seed input: capped value {capped_runs[0]['value']!r} does not start with {seed_plan['capPrefix']!r}")
    if seed_plan["backspacesToClearCappedField"] not in [run["backspaces"] for run in capped_runs]:
        raise InvalidInput(
            f"seed input: no capped run cleared with exactly "
            f"{seed_plan['backspacesToClearCappedField']} backspaces (observed {capped_runs})")

    # Lifecycle: one shutdown, one dispose, dispose last, shared assets alive at
    # shutdown, every handle zero and the atlas pixmap disposed afterwards.
    shutdowns = [event for event in events if event["event"] == "shutdown"]
    disposes = [event for event in events if event["event"] == "dispose"]
    if len(shutdowns) != 1 or len(disposes) != 1:
        raise InvalidInput(f"lifecycle: shutdown={len(shutdowns)} dispose={len(disposes)}, expected exactly one each")
    if events[-1] is not disposes[0]:
        raise InvalidInput("lifecycle: dispose must be the final event")
    if shutdowns[0]["frame"] > disposes[0]["frame"]:
        raise InvalidInput("lifecycle: shutdown must precede dispose")
    world_handle = detail_fields(shutdowns[0]["detail"]).get("worldHandle")
    if world_handle in (None, "0"):
        raise InvalidInput("lifecycle: shared assets must still be owned at shutdown")
    disposed = detail_fields(disposes[0]["detail"])
    for handle in plan["lifecycle"]["handles"]:
        if disposed.get(handle) != "0":
            raise InvalidInput(f"lifecycle: {handle} handle after dispose is {disposed.get(handle)!r}, expected '0'")
    pixmap = disposed.get("atlasPixmapDisposed")
    if pixmap != "true":
        raise InvalidInput(f"lifecycle: atlasPixmapDisposed={pixmap!r}, expected 'true'")
    if any(event["event"] == "FAILURE" for event in events):
        raise InvalidInput("events: a FAILURE event is present")


# -------------------------------------------------------------------- compare


def compare_reports(reference, candidate, plan):
    """Compares the two validated reports on deterministic planned captures."""
    problems = []
    compared = []
    excluded = []
    for planned, left, right in zip(plan["captures"], reference, candidate):
        case_id = planned["id"]
        if not planned["compare"]:
            excluded.append(case_id)
            if left["deterministic"] or right["deterministic"]:
                problems.append(f"{case_id}: excluded capture is marked deterministic")
            continue
        for key in ("width", "height", "pngSha256", "colorSamples"):
            if left[key] != right[key]:
                problems.append(f"{case_id}: {key} differs: {left[key]} vs {right[key]}")
        compared.append(case_id)
    return {"equal": not problems, "compared": compared, "excluded": excluded, "problems": problems}


# ------------------------------------------------------------------------ PNG


def decode_png(data, where):
    """Decodes 8-bit non-interlaced RGBA/RGB PNG into (width, height, rgba)."""
    if not data.startswith(PNG_SIGNATURE):
        raise InvalidInput(f"{where}: not a PNG file")
    position = len(PNG_SIGNATURE)
    header = None
    compressed = bytearray()
    while position + 8 <= len(data):
        length = struct.unpack(">I", data[position:position + 4])[0]
        kind = data[position + 4:position + 8]
        payload = data[position + 8:position + 8 + length]
        crc = data[position + 8 + length:position + 12 + length]
        if len(payload) != length or len(crc) != 4:
            raise InvalidInput(f"{where}: truncated PNG chunk {kind!r}")
        if struct.unpack(">I", crc)[0] != zlib.crc32(kind + payload) & 0xFFFFFFFF:
            raise InvalidInput(f"{where}: CRC mismatch in PNG chunk {kind!r}")
        position += 12 + length
        if kind == b"IHDR":
            header = struct.unpack(">IIBBBBB", payload)
        elif kind == b"IDAT":
            compressed += payload
        elif kind == b"IEND":
            break
    if header is None:
        raise InvalidInput(f"{where}: PNG has no IHDR")
    width, height, bit_depth, color_type, compression, filtering, interlace = header
    if bit_depth != 8 or compression != 0 or filtering != 0 or interlace != 0:
        raise InvalidInput(
            f"{where}: unsupported PNG (depth={bit_depth} compression={compression} filter={filtering} interlace={interlace})")
    channels = {6: 4, 2: 3}.get(color_type)
    if channels is None:
        raise InvalidInput(f"{where}: unsupported PNG color type {color_type}")
    try:
        raw = zlib.decompress(bytes(compressed))
    except zlib.error as failure:
        raise InvalidInput(f"{where}: corrupt PNG image data: {failure}") from failure
    stride = width * channels
    if len(raw) != height * (stride + 1):
        raise InvalidInput(f"{where}: PNG data length {len(raw)} != expected {height * (stride + 1)}")
    rows = []
    previous = bytearray(stride)
    offset = 0
    for _ in range(height):
        filter_type = raw[offset]
        offset += 1
        row = bytearray(raw[offset:offset + stride])
        offset += stride
        for index in range(stride):
            left = row[index - channels] if index >= channels else 0
            up = previous[index]
            upper_left = previous[index - channels] if index >= channels else 0
            if filter_type == 0:
                pass
            elif filter_type == 1:
                row[index] = (row[index] + left) & 0xFF
            elif filter_type == 2:
                row[index] = (row[index] + up) & 0xFF
            elif filter_type == 3:
                row[index] = (row[index] + ((left + up) >> 1)) & 0xFF
            elif filter_type == 4:
                estimate = left + up - upper_left
                distances = (abs(estimate - left), abs(estimate - up), abs(estimate - upper_left))
                predictor = (left, up, upper_left)[distances.index(min(distances))]
                row[index] = (row[index] + predictor) & 0xFF
            else:
                raise InvalidInput(f"{where}: unknown PNG filter {filter_type}")
        rows.append(row)
        previous = row
    rgba = bytearray()
    for row in rows:
        if channels == 4:
            rgba += row
        else:
            for index in range(0, len(row), 3):
                rgba += row[index:index + 3] + b"\xff"
    return width, height, bytes(rgba)


def verify_images(report, captures, png_dir, side):
    """Checks every PNG byte identity for one side; returns per-id decoded RGBA."""
    if png_dir is None:
        return None
    png_dir = Path(png_dir)
    decoded = {}
    for capture in captures:
        path = png_dir / f"{capture['id']}.png"
        if not path.exists():
            raise InvalidInput(f"{side}: missing PNG {path} for {capture['id']}")
        data = path.read_bytes()
        if hashlib.sha256(data).hexdigest() != capture["pngSha256"]:
            raise InvalidInput(f"{side}: {path.name} SHA-256 does not match the report")
        width, height, rgba = decode_png(data, f"{side}:{path.name}")
        if (width, height) != (capture["width"], capture["height"]):
            raise InvalidInput(
                f"{side}: {path.name} decodes to {width}x{height} != reported {capture['width']}x{capture['height']}")
        decoded[capture["id"]] = (width, height, rgba)
    return decoded


def compare_pixels(reference, candidate, plan):
    """Pixel equality for planned comparable captures; keeps the first difference."""
    problems = []
    compared = []
    for planned in plan["captures"]:
        if not planned["compare"]:
            continue
        case_id = planned["id"]
        width, height, left = reference[case_id]
        rwidth, rheight, right = candidate[case_id]
        if (width, height) != (rwidth, rheight):
            problems.append(f"{case_id}: decoded sizes differ")
            continue
        differing = 0
        first = None
        for index in range(width * height):
            base = index * 4
            if left[base:base + 4] != right[base:base + 4]:
                differing += 1
                if first is None:
                    first = {
                        "pixel": [index % width, index // width],
                        "referenceRGBA": left[base:base + 4].hex(),
                        "candidateRGBA": right[base:base + 4].hex(),
                    }
        if differing:
            problems.append(f"{case_id}: {differing} differing pixels, first {first}")
        compared.append({"id": case_id, "differingPixels": differing, "firstDifference": first})
    return {"equal": not problems, "compared": compared, "problems": problems}


# --------------------------------------------------------------------- result


def evaluate(reference_path, candidate_path, plan, mode="report",
             reference_png_dir=None, candidate_png_dir=None):
    """Runs the full check; returns a deterministic result document."""
    reference = load_json(reference_path)
    candidate = load_json(candidate_path)
    reference_captures = validate_report(reference, "reference", plan)
    candidate_captures = validate_report(candidate, "candidate", plan)
    for key in GL_KEYS:
        if reference["gl"][key] != candidate["gl"][key]:
            raise InvalidInput(
                f"gl.{key}: reference {reference['gl'][key]!r} != candidate {candidate['gl'][key]!r}; "
                "both revisions must run in the same environment")
    if reference["window"] != candidate["window"]:
        raise InvalidInput(f"window: {reference['window']} != {candidate['window']}")

    comparison = compare_reports(reference_captures, candidate_captures, plan)
    results = {
        REPORT_VALID: "PASS",
        IMAGE_BYTES_VERIFIED: "NOT_RUN",
        PIXELS_EQUIVALENT: "NOT_RUN",
        LIFECYCLE_VERIFIED: "PASS",
    }
    images = None
    pixels = None
    if mode == "full":
        reference_images = verify_images(reference, reference_captures, reference_png_dir, "reference")
        candidate_images = verify_images(candidate, candidate_captures, candidate_png_dir, "candidate")
        results[IMAGE_BYTES_VERIFIED] = "PASS"
        images = {"verified": sorted(reference_images)}
        pixels = compare_pixels(reference_images, candidate_images, plan)
        results[PIXELS_EQUIVALENT] = "PASS" if pixels["equal"] else "DIFFERENT"
    status = "PASS" if comparison["equal"] and (pixels is None or pixels["equal"]) else "DIFFERENT"
    return {
        "schema": "gl-qualification-result/1",
        "mode": mode,
        "results": results,
        "status": status,
        "exitCode": 0 if status == "PASS" else 1,
        "comparison": comparison,
        "pixels": pixels,
        "images": images,
        "reports": {
            "reference": {"sha256": sha256_file(reference_path), "size": os.path.getsize(reference_path)},
            "candidate": {"sha256": sha256_file(candidate_path), "size": os.path.getsize(candidate_path)},
        },
    }


# -------------------------------------------------------------------- receipt


def build_receipt(result, plan, plan_path, tool_path, reference_revision, candidate_revision):
    return {
        "schema": SCHEMA_RECEIPT,
        "tool": {"name": "verify_gl_qualification", "version": TOOL_VERSION, "sha256": sha256_file(tool_path)},
        "plan": {"id": plan["planId"], "sha256": sha256_file(plan_path)},
        "mode": result["mode"],
        "revisions": {"reference": reference_revision, "candidate": candidate_revision},
        "inputs": result.get("reports", {}),
        "results": result["results"],
        "comparison": result.get("comparison"),
        "pixels": result.get("pixels"),
        "images": result.get("images"),
        "status": result["status"],
        "exitCode": result["exitCode"],
    }


def write_atomic(path, document):
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(document, indent=2, sort_keys=True) + "\n"
    handle, temporary = tempfile.mkstemp(prefix=path.name + ".", dir=str(path.parent))
    try:
        with os.fdopen(handle, "w", encoding="utf-8") as stream:
            stream.write(text)
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(temporary, path)
    finally:
        if os.path.exists(temporary):
            os.unlink(temporary)


def verify_receipt(path, recomputed):
    """Recomputes every deterministic receipt field; a stale receipt is invalid."""
    receipt = load_json(path)
    if not isinstance(receipt, dict) or receipt.get("schema") != SCHEMA_RECEIPT:
        raise InvalidInput(f"{path}: not a {SCHEMA_RECEIPT} document")
    for key in ("tool", "plan", "inputs", "results", "comparison", "pixels", "images", "status", "exitCode", "mode"):
        if canonical(receipt.get(key)) != canonical(recomputed.get(key)):
            raise InvalidInput(f"{path}: receipt field {key!r} is stale: {canonical(receipt.get(key))} != {canonical(recomputed.get(key))}")
    return receipt


# ------------------------------------------------------------------------ CLI


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("reference")
    parser.add_argument("candidate")
    parser.add_argument("--plan", default=str(Path(__file__).with_name("gl-qualification-plan.json")))
    parser.add_argument("--mode", choices=("report", "full"), default="report")
    parser.add_argument("--reference-png-dir")
    parser.add_argument("--candidate-png-dir")
    parser.add_argument("--reference-revision", default="")
    parser.add_argument("--candidate-revision", default="")
    parser.add_argument("--receipt")
    parser.add_argument("--verify-receipt")
    parser.add_argument("--json-out")
    args = parser.parse_args(argv)
    if args.mode == "full" and not (args.reference_png_dir and args.candidate_png_dir):
        parser.error("--mode full requires --reference-png-dir and --candidate-png-dir")
    plan = None
    try:
        plan = load_plan(args.plan)
        result = evaluate(args.reference, args.candidate, plan, args.mode,
                          args.reference_png_dir, args.candidate_png_dir)
        receipt = build_receipt(result, plan, args.plan, __file__,
                                args.reference_revision, args.candidate_revision)
        if args.verify_receipt:
            verify_receipt(args.verify_receipt, receipt)
            result["receiptVerified"] = True
        if args.receipt:
            write_atomic(args.receipt, receipt)
        if args.json_out:
            write_atomic(args.json_out, result)
        print(json.dumps(result, indent=2, sort_keys=True))
        return result["exitCode"]
    except InvalidInput as failure:
        result = {
            "schema": "gl-qualification-result/1",
            "mode": args.mode,
            "results": {REPORT_VALID: "INVALID", IMAGE_BYTES_VERIFIED: "NOT_RUN",
                        PIXELS_EQUIVALENT: "NOT_RUN", LIFECYCLE_VERIFIED: "NOT_RUN"},
            "status": "INVALID",
            "exitCode": 2,
            "problems": [str(failure)],
        }
        if args.receipt and plan is not None:
            # Fail closed: an old PASS receipt must not survive this error.
            receipt = build_receipt(result, plan, args.plan, __file__,
                                    args.reference_revision, args.candidate_revision)
            receipt["problems"] = result["problems"]
            write_atomic(args.receipt, receipt)
        elif args.receipt:
            write_atomic(args.receipt, {"schema": SCHEMA_RECEIPT, "status": "INVALID", "exitCode": 2,
                                        "problems": result["problems"]})
        print(json.dumps(result, indent=2, sort_keys=True), file=sys.stdout)
        return 2


if __name__ == "__main__":
    sys.exit(main())
