"""Build the week 3-4 verification CSVs from per-frame OCR output.

The frame TSV is produced by running tools/device/ocr_status.py over the
captured screenshots:

    python tools/device/ocr_status.py shot-*.png > frames.tsv
    python tools/device/build_week34_csv.py frames.tsv

Frame file names must start with one of the scenario prefixes below; the prefix
decides which test set and scenario the row is filed under.
"""

from __future__ import annotations

import argparse
import csv
import statistics
from pathlib import Path

SCENARIOS = {
    "pos-": ("week3-recognition", "live-face-registered"),
    "print-": ("week4-liveness", "print-photo"),
    "screen-": ("week4-liveness", "screen-replay"),
    "live-": ("week4-liveness", "live-face"),
}

COLUMNS = [
    "file", "faces", "liveness", "live_prob", "identity", "identity_name",
    "similarity", "detection_ms", "heavy_ms", "fps",
]


def load_rows(path: Path) -> list[dict]:
    rows: list[dict] = []
    with open(path, encoding="utf-8-sig") as handle:
        for line in handle:
            line = line.rstrip("\n")
            if not line or line.startswith("file\t"):
                continue
            parts = line.split("\t")
            if len(parts) < len(COLUMNS):
                parts += [""] * (len(COLUMNS) - len(parts))
            rows.append(dict(zip(COLUMNS, parts)))
    return rows


def scenario_of(name: str) -> tuple[str, str]:
    for prefix, value in SCENARIOS.items():
        if name.startswith(prefix):
            return value
    return ("unknown", "unknown")


def to_float(value: str) -> float | None:
    try:
        return float(value)
    except (TypeError, ValueError):
        return None


def write_samples(rows: list[dict], out_dir: Path) -> Path:
    out = out_dir / "week3-recognition-samples.csv"
    with open(out, "w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle)
        writer.writerow([
            "test_set", "scenario", "frame", "faces", "liveness", "live_prob",
            "identity", "identity_name", "similarity", "detection_ms",
            "heavy_ms", "fps",
        ])
        for row in rows:
            test_set, scenario = scenario_of(row["file"])
            writer.writerow([
                test_set, scenario, row["file"], row["faces"], row["liveness"],
                row["live_prob"], row["identity"], row["identity_name"],
                row["similarity"], row["detection_ms"], row["heavy_ms"], row["fps"],
            ])
    return out


def summarise(rows: list[dict], scenario: str) -> dict:
    subset = [row for row in rows if scenario_of(row["file"])[1] == scenario]
    probs = [value for value in (to_float(row["live_prob"]) for row in subset) if value is not None]
    sims = [value for value in (to_float(row["similarity"]) for row in subset) if value is not None]
    detect = [value for value in (to_float(row["detection_ms"]) for row in subset) if value is not None]
    heavy = [value for value in (to_float(row["heavy_ms"]) for row in subset) if value is not None]
    fps = [value for value in (to_float(row["fps"]) for row in subset) if value is not None]
    matched = sum(1 for row in subset if row["identity"] == "match")
    ordered = sorted(detect)
    return {
        "scenario": scenario,
        "frames": len(subset),
        "live_prob_frames": len(probs),
        "live_prob_mean": round(statistics.mean(probs), 3) if probs else "",
        "live_prob_min": min(probs) if probs else "",
        "live_prob_max": max(probs) if probs else "",
        "verdict": "real" if probs and statistics.mean(probs) >= 0.65 else ("attack" if probs else ""),
        "matched_frames": matched,
        "similarity_frames": len(sims),
        "similarity_mean": round(statistics.mean(sims), 3) if sims else "",
        "similarity_min": min(sims) if sims else "",
        "similarity_max": max(sims) if sims else "",
        "detection_ms_mean": round(statistics.mean(detect), 1) if detect else "",
        "detection_ms_p95": ordered[max(0, int(len(ordered) * 0.95) - 1)] if ordered else "",
        "heavy_ms_mean": round(statistics.mean(heavy), 1) if heavy else "",
        "fps_mean": round(statistics.mean(fps), 1) if fps else "",
    }


def write_summary(rows: list[dict], out_dir: Path) -> Path:
    out = out_dir / "week4-liveness-summary.csv"
    columns = [
        "scenario", "frames", "live_prob_frames", "live_prob_mean", "live_prob_min",
        "live_prob_max", "verdict", "matched_frames", "similarity_frames",
        "similarity_mean", "similarity_min", "similarity_max", "detection_ms_mean",
        "detection_ms_p95", "heavy_ms_mean", "fps_mean",
    ]
    with open(out, "w", encoding="utf-8", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=columns)
        writer.writeheader()
        for scenario in ("live-face", "print-photo", "screen-replay"):
            writer.writerow(summarise(rows, scenario))
    return out


def main() -> None:
    repo = Path(__file__).resolve().parents[2]
    parser = argparse.ArgumentParser()
    parser.add_argument("frames", type=Path, help="TSV emitted by ocr_status.py")
    parser.add_argument("--out-dir", type=Path, default=repo / "experiments")
    args = parser.parse_args()

    args.out_dir.mkdir(parents=True, exist_ok=True)
    rows = load_rows(args.frames)
    samples = write_samples(rows, args.out_dir)
    summary = write_summary(rows, args.out_dir)
    print(f"samples={samples}")
    print(f"summary={summary}")
    print(summary.read_text(encoding="utf-8"))


if __name__ == "__main__":
    main()
