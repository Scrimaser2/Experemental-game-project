#!/usr/bin/env python3
"""Verify a downloaded result archive before extracting it."""

from __future__ import annotations

import argparse
from pathlib import Path
import sys

from benchmark_protocol import ValidationError, verify_result_archive


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("--checksum", type=Path)
    args = parser.parse_args()
    try:
        digest = verify_result_archive(args.archive, args.checksum)
    except (ValidationError, OSError) as error:
        print(f"archive verification failed: {error}", file=sys.stderr)
        return 2
    print(f"verified={args.archive}\nsha256={digest}\narchive_members=SAFE")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
