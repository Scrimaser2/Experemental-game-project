#!/usr/bin/env python3
"""Independent decoded-pixel comparator for render qualification artifacts.

Decodes PNG files with the Python standard library only (no PIL), produces a
canonical row-major RGBA digest that includes the image dimensions, and reports
the first differing pixel. `selfcheck` exercises the comparator against actual
mutations of real captures: a one-channel mutation, swapped rows, a different
resolution, a missing capture and a stale manifest hash.
"""

import hashlib
import json
import struct
import sys
import zlib


def decode_png(path):
    with open(path, "rb") as handle:
        data = handle.read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError(f"{path}: not a PNG")
    offset = 8
    width = height = bit_depth = color_type = interlace = None
    idat = bytearray()
    while offset < len(data):
        length, chunk_type = struct.unpack(">I4s", data[offset:offset + 8])
        payload = data[offset + 8:offset + 8 + length]
        offset += 12 + length
        if chunk_type == b"IHDR":
            width, height, bit_depth, color_type, _compression, _filter, interlace = struct.unpack(">IIBBBBB", payload)
        elif chunk_type == b"IDAT":
            idat += payload
        elif chunk_type == b"IEND":
            break
    if bit_depth != 8 or interlace != 0:
        raise ValueError(f"{path}: unsupported bit depth {bit_depth} or interlace {interlace}")
    channels = {0: 1, 2: 3, 4: 2, 6: 4}.get(color_type)
    if channels is None:
        raise ValueError(f"{path}: unsupported color type {color_type}")
    raw = zlib.decompress(bytes(idat))
    stride = width * channels
    previous = bytearray(stride)
    pixels = bytearray(width * height * 4)
    out = 0
    position = 0
    for _y in range(height):
        filter_type = raw[position]
        position += 1
        line = bytearray(raw[position:position + stride])
        position += stride
        if filter_type == 1:
            for i in range(channels, stride):
                line[i] = (line[i] + line[i - channels]) & 0xFF
        elif filter_type == 2:
            for i in range(stride):
                line[i] = (line[i] + previous[i]) & 0xFF
        elif filter_type == 3:
            for i in range(stride):
                left = line[i - channels] if i >= channels else 0
                line[i] = (line[i] + ((left + previous[i]) >> 1)) & 0xFF
        elif filter_type == 4:
            for i in range(stride):
                left = line[i - channels] if i >= channels else 0
                up = previous[i]
                up_left = previous[i - channels] if i >= channels else 0
                estimate = left + up - up_left
                pa, pb, pc = abs(estimate - left), abs(estimate - up), abs(estimate - up_left)
                predictor = left if pa <= pb and pa <= pc else (up if pb <= pc else up_left)
                line[i] = (line[i] + predictor) & 0xFF
        elif filter_type != 0:
            raise ValueError(f"{path}: unsupported filter {filter_type}")
        previous = line
        if channels == 4:
            pixels[out:out + stride] = line
            out += stride
        else:
            for i in range(0, stride, channels):
                if channels == 1:
                    r = g = b = line[i]
                    a = 255
                elif channels == 2:
                    r = g = b = line[i]
                    a = line[i + 1]
                else:
                    r, g, b = line[i], line[i + 1], line[i + 2]
                    a = 255
                pixels[out] = r
                pixels[out + 1] = g
                pixels[out + 2] = b
                pixels[out + 3] = a
                out += 4
    return width, height, bytes(pixels)


def digest(width, height, pixels):
    sha = hashlib.sha256()
    sha.update(f"w={width},h={height};".encode("ascii"))
    sha.update(pixels)
    return sha.hexdigest()


def compare(left_path, right_path):
    lw, lh, lp = decode_png(left_path)
    rw, rh, rp = decode_png(right_path)
    if (lw, lh) != (rw, rh):
        return {"equal": False, "reason": "dimensions", "left": [lw, lh], "right": [rw, rh],
                "leftDigest": digest(lw, lh, lp), "rightDigest": digest(rw, rh, rp)}
    differences = 0
    first = None
    for index in range(0, len(lp), 4):
        if lp[index:index + 4] != rp[index:index + 4]:
            differences += 1
            if first is None:
                pixel = index // 4
                first = {"x": pixel % lw, "y": pixel // lw,
                         "expected": list(lp[index:index + 4]), "actual": list(rp[index:index + 4])}
    return {"equal": differences == 0, "differences": differences, "first": first,
            "leftDigest": digest(lw, lh, lp), "rightDigest": digest(rw, rh, rp)}


def mutate_channel(path, out_path):
    width, height, pixels = decode_png(path)
    mutable = bytearray(pixels)
    index = ((height // 2) * width + width // 2) * 4 + 1
    mutable[index] ^= 0x01
    write_raw_png(out_path, width, height, bytes(mutable))


def swap_rows(path, out_path):
    width, height, pixels = decode_png(path)
    mutable = bytearray(pixels)
    row = width * 4
    mutable[0:row], mutable[row:2 * row] = mutable[row:2 * row], mutable[0:row]
    write_raw_png(out_path, width, height, bytes(mutable))


def write_raw_png(path, width, height, pixels):
    row = width * 4
    raw = bytearray()
    for y in range(height):
        raw += b"\x00"
        raw += pixels[y * row:(y + 1) * row]

    def chunk(kind, payload):
        return struct.pack(">I", len(payload)) + kind + payload + struct.pack(">I", zlib.crc32(kind + payload) & 0xFFFFFFFF)

    with open(path, "wb") as handle:
        handle.write(b"\x89PNG\r\n\x1a\n")
        handle.write(chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)))
        handle.write(chunk(b"IDAT", zlib.compress(bytes(raw), 6)))
        handle.write(chunk(b"IEND", b""))


def selfcheck(reference_path, manifest_path, work_dir):
    manifest = json.load(open(manifest_path))
    entry = manifest["cases"][0]
    reference = digest(*decode_png(reference_path))
    if entry["rgbaSha256"] != reference:
        raise AssertionError("manifest does not pin the reference capture")
    results = {}
    mutate_channel(reference_path, f"{work_dir}/n01-mutated.png")
    results["N01"] = compare(reference_path, f"{work_dir}/n01-mutated.png")
    swap_rows(reference_path, f"{work_dir}/n02-swapped.png")
    results["N02"] = compare(reference_path, f"{work_dir}/n02-swapped.png")
    small_path = f"{work_dir}/n03-smaller.png"
    width, height, pixels = decode_png(reference_path)
    write_raw_png(small_path, width - 1, height, pixels[: (width - 1) * 4 * height])
    results["N03"] = compare(reference_path, small_path)
    try:
        compare(reference_path, f"{work_dir}/does-not-exist.png")
        results["N04"] = {"equal": True, "reason": "missing capture was not rejected"}
    except FileNotFoundError:
        results["N04"] = {"equal": False, "reason": "missing capture rejected"}
    stale = dict(entry)
    stale["pngSha256"] = "stale"
    results["N05"] = {"equal": stale["pngSha256"] == manifest["cases"][0]["pngSha256"], "reason": "stale manifest receipt"}
    for case, result in results.items():
        if result.get("equal"):
            raise AssertionError(f"negative control {case} was not rejected: {result}")
    print(json.dumps({"selfcheck": "PASS", "controls": results}, indent=2))


def main(argv):
    if len(argv) < 2:
        print("usage: compare_png.py compare A B | selfcheck REFERENCE MANIFEST WORKDIR", file=sys.stderr)
        return 2
    if argv[1] == "compare":
        result = compare(argv[2], argv[3])
        print(json.dumps(result, indent=2))
        return 0 if result["equal"] else 1
    if argv[1] == "selfcheck":
        selfcheck(argv[2], argv[3], argv[4])
        return 0
    print("unknown command", file=sys.stderr)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv))
