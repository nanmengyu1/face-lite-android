"""Summarize real FaceLite Week 7 CSV files without fabricating missing data."""

from __future__ import annotations

import argparse
import csv
import html
import statistics
from collections import defaultdict
from pathlib import Path


GROUP_FIELDS = (
    "mode",
    "model_variant",
    "backpressure_policy",
    "thread_count",
    "queue_capacity",
    "in_flight_limit",
)

METRIC_FIELDS = (
    "detection_ms",
    "liveness_ms",
    "recognition_ms",
    "end_to_end_ms",
    "ipc_ms",
)


def percentile(values: list[float], fraction: float) -> float:
    ordered = sorted(values)
    index = round((len(ordered) - 1) * fraction)
    return ordered[index]


def parse_number(value: str | None) -> float | None:
    if value is None or value.strip() == "":
        return None
    try:
        return float(value)
    except ValueError:
        return None


def load_rows(directory: Path) -> list[dict[str, str]]:
    rows: list[dict[str, str]] = []
    for path in sorted(directory.glob("*.csv")):
        with path.open("r", encoding="utf-8-sig", newline="") as stream:
            reader = csv.DictReader(stream)
            for row in reader:
                row["_source_file"] = path.name
                rows.append(row)
    return rows


def summarize(rows: list[dict[str, str]]) -> list[dict[str, object]]:
    groups: dict[tuple[str, ...], list[dict[str, str]]] = defaultdict(list)
    for row in rows:
        groups[tuple(row.get(field, "") for field in GROUP_FIELDS)].append(row)

    output: list[dict[str, object]] = []
    for key, group in sorted(groups.items()):
        successes = [row for row in group if row.get("status") == "success"]
        record: dict[str, object] = dict(zip(GROUP_FIELDS, key))
        record["samples"] = len(successes)
        record["failed_rows"] = len(group) - len(successes)
        record["coalesced_frames"] = max(
            (parse_number(row.get("coalesced_frames")) or 0 for row in group),
            default=0,
        )
        record["model_size_bytes"] = max(
            (parse_number(row.get("model_size_bytes")) or 0 for row in group),
            default=0,
        )
        for field in METRIC_FIELDS:
            values = [
                number
                for row in successes
                if (number := parse_number(row.get(field))) is not None
            ]
            if values:
                record[f"{field}_mean"] = statistics.fmean(values)
                record[f"{field}_p50"] = percentile(values, 0.50)
                record[f"{field}_p95"] = percentile(values, 0.95)
                record[f"{field}_min"] = min(values)
                record[f"{field}_max"] = max(values)
            else:
                record[f"{field}_mean"] = None
                record[f"{field}_p50"] = None
                record[f"{field}_p95"] = None
                record[f"{field}_min"] = None
                record[f"{field}_max"] = None
        output.append(record)
    return output


def write_csv(path: Path, rows: list[dict[str, object]]) -> None:
    if not rows:
        raise RuntimeError("No Week 7 rows found")
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0].keys()))
        writer.writeheader()
        writer.writerows(rows)


def write_markdown(path: Path, rows: list[dict[str, object]]) -> None:
    lines = [
        "# Week 7 Summary",
        "",
        "Generated only from collected `runs_*.csv` files.",
        "",
        "| Mode | Model | Backpressure | Threads | Samples | Dropped | End-to-end mean | P50 | P95 |",
        "|---|---|---|---:|---:|---:|---:|---:|---:|",
    ]
    for row in rows:
        failed = int(row["failed_rows"])
        coalesced = int(row["coalesced_frames"])
        lines.append(
            f"| {row['mode']} | {row['model_variant']} | {row['backpressure_policy']} | "
            f"{row['thread_count']} | {row['samples']} | {failed + coalesced} | "
            f"{row['end_to_end_ms_mean']} | {row['end_to_end_ms_p50']} | "
            f"{row['end_to_end_ms_p95']} |"
        )
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def write_svg(path: Path, rows: list[dict[str, object]]) -> None:
    width = 960
    row_height = 34
    top = 60
    chart_height = max(120, top + len(rows) * row_height + 30)
    values = [
        float(row["end_to_end_ms_p95"])
        for row in rows
        if row["end_to_end_ms_p95"] is not None
    ]
    maximum = max(values, default=0.0) or 1.0
    content = [
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{chart_height}">',
        '<rect width="100%" height="100%" fill="white"/>',
        '<text x="20" y="32" font-size="22" font-family="Arial">Week 7 End-to-End P95</text>',
    ]
    for index, row in enumerate(rows):
        y = top + index * row_height
        label = html.escape(
            f"{row['mode']} {row['model_variant']} {row['backpressure_policy']} "
            f"{row['thread_count']}t"
        )
        value = row["end_to_end_ms_p95"]
        bar_width = 0 if value is None else int(float(value) / maximum * 600)
        content.append(
            f'<text x="20" y="{y + 17}" font-size="13" font-family="Arial">{label}</text>'
        )
        content.append(
            f'<rect x="330" y="{y}" width="{bar_width}" height="22" fill="#3667a6"/>'
        )
        value_text = "-" if value is None else f"{float(value):.1f} ms"
        content.append(
            f'<text x="{340 + bar_width}" y="{y + 16}" font-size="13" '
            f'font-family="Arial">{value_text}</text>'
        )
    content.append("</svg>")
    path.write_text("\n".join(content), encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "input",
        nargs="?",
        type=Path,
        default=Path("experiments/week7/raw"),
    )
    parser.add_argument(
        "--output",
        type=Path,
        default=Path("experiments/week7/summary"),
    )
    args = parser.parse_args()

    if not args.input.is_dir():
        raise SystemExit(f"Input directory does not exist: {args.input}")
    rows = load_rows(args.input)
    if not rows:
        raise SystemExit("No CSV rows found; collect real data before summarizing.")
    summary = summarize(rows)
    args.output.mkdir(parents=True, exist_ok=True)
    write_csv(args.output / "summary.csv", summary)
    write_markdown(args.output / "summary.md", summary)
    write_svg(args.output / "end_to_end_p95.svg", summary)
    print(f"Written {len(summary)} groups to {args.output}")


if __name__ == "__main__":
    main()
