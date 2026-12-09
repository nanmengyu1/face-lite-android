"""Drive the device UI by OCR: locate on-screen text, then tap it through adb.

Commands:
  dump                      print every recognized text with its tap center
  tap-text <needle>         tap the center of the best matching text
  tap-xy <x> <y>            tap an absolute device coordinate
  shot <path>               take a screenshot and copy it locally

The ADB path comes from %ADB% and defaults to the SDK copy on this machine.
"""
from __future__ import annotations

import os
import subprocess
import sys
import tempfile
from pathlib import Path

import numpy as np
from PIL import Image
from rapidocr_onnxruntime import RapidOCR

ADB = os.environ.get("ADB", r"E:\lol\cdk\platform-tools\adb.exe")
ENGINE = RapidOCR()
REMOTE_SHOT = "/sdcard/dsh-ui.png"


def adb(*args: str) -> str:
    out = subprocess.run([ADB, *args], capture_output=True, text=True, encoding="utf-8", errors="replace")
    if out.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)} failed: {out.stderr.strip()}")
    return out.stdout


def screenshot(path: Path) -> Path:
    adb("shell", "screencap", "-p", REMOTE_SHOT)
    adb("pull", REMOTE_SHOT, str(path))
    return path


def ocr(image_path: Path) -> list[tuple[str, float, float, float]]:
    """Return (text, center_x, center_y, score) in device pixels."""
    image = np.array(Image.open(image_path).convert("RGB"))
    result, _ = ENGINE(image)
    items: list[tuple[str, float, float, float]] = []
    if not result:
        return items
    for box, text, score in result:
        xs = [point[0] for point in box]
        ys = [point[1] for point in box]
        items.append((text, sum(xs) / len(xs), sum(ys) / len(ys), float(score)))
    return items


def best_match(items, needle: str):
    exact = [item for item in items if item[0] == needle]
    if exact:
        return exact[0]
    partial = [item for item in items if needle in item[0]]
    if partial:
        return max(partial, key=lambda item: item[3])
    return None


def main() -> None:
    if len(sys.argv) < 2:
        print(__doc__)
        return
    command = sys.argv[1]
    tmp = Path(tempfile.gettempdir()) / "dsh-ui.png"

    if command == "dump":
        screenshot(tmp)
        for text, cx, cy, score in sorted(ocr(tmp), key=lambda item: item[2]):
            print(f"{int(cx):4d} {int(cy):4d} {score:.2f} {text}")

    elif command == "shot":
        target = Path(sys.argv[2])
        screenshot(target)
        print(target)

    elif command == "tap-text":
        needle = sys.argv[2]
        screenshot(tmp)
        hit = best_match(ocr(tmp), needle)
        if not hit:
            raise SystemExit(f"text not found: {needle}")
        text, cx, cy, _ = hit
        adb("shell", "input", "tap", str(int(cx)), str(int(cy)))
        print(f"tapped '{text}' at {int(cx)},{int(cy)}")

    elif command == "tap-xy":
        adb("shell", "input", "tap", sys.argv[2], sys.argv[3])
        print(f"tapped {sys.argv[2]},{sys.argv[3]}")

    else:
        raise SystemExit(f"unknown command: {command}")


if __name__ == "__main__":
    main()
