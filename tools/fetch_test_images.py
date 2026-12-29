#!/usr/bin/env python3
"""Downloads the pictures the screenshot tests asked for but did not find (app/build/missing-images.txt).

They are only used by tests. Talk pictures: media.ccc.de, CC BY 4.0. Large pictures are scaled down with ImageMagick.
"""
import pathlib
import subprocess
from concurrent.futures import ThreadPoolExecutor

ROOT = pathlib.Path(__file__).resolve().parent.parent / "app"
TARGET = ROOT / "src/test/resources/fixtures/images"


def fetch(line: str) -> str:
    url, name = line.split()
    if not url.startswith("https://"):
        return f"skipped {url}"
    file = TARGET / name
    done = subprocess.run(["curl", "-sfL", "--retry", "3", "-m", "40", "-o", file, url])
    if done.returncode:
        file.unlink(missing_ok=True)
        return f"FAILED {url}"
    return f"{file.stat().st_size:8} {url}"


TARGET.mkdir(parents=True, exist_ok=True)
wanted = ROOT / "build/missing-images.txt"
with ThreadPoolExecutor(6) as pool:
    print("\n".join(pool.map(fetch, sorted(set(wanted.read_text().splitlines())))))
wanted.unlink()
