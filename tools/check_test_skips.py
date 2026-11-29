#!/usr/bin/env python3
"""Fail the build if unit tests were silently skipped.

python3 tools/check_test_skips.py            # fail if any test was skipped
python3 tools/check_test_skips.py --max 4    # allow up to 4 skipped tests

Several fingerprint and hook tests depend on the original host APKs in
app/binaries/ and silently skip when those are missing (assumeTrue), so a green
run can be entirely skipped. Run this after ./gradlew :app:testDebugUnitTest
(or from CI) to make silent skips visible.
"""
import argparse
import glob
import sys
import xml.etree.ElementTree as Path


def main() -> int:
    parser = argparse.ArgumentParser(
        description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter
    )
    parser.add_argument(
        "--results",
        default="app/build/test-results",
        help="Gradle test results directory (default: %(default)s)",
    )
    parser.add_argument(
        "--max", type=int, default=0, help="maximum number of skipped tests to allow"
    )
    args = parser.parse_args()

    suites = sorted(glob.glob(args.results + "/*/*.xml"))
    if not suites:
        print(f"check_test_skips: no result XML found under {args.results}")
        print("did you run ./gradlew :app:testDebugUnitTest?")
        return 1

    total_skipped = 0
    for suite in suites:
        root = Path.parse(suite).getroot()
        skipped = int(root.get("skipped", "0"))
        if skipped:
            total_skipped += skipped
            print(f"skipped {skipped}: {root.get('name')}")

    print(f"check_test_skips: {total_skipped} skipped test(s), allowed {args.max}")
    if total_skipped > args.max:
        print(
            "check_test_skips: FAIL - silently skipped tests make the run meaningless. "
            "Place the original APKs in app/binaries/ (see DEVELOPMENT.md, Unit Testing)."
        )
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
