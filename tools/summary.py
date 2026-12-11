import csv
import statistics
import sys


def percentile(sorted_values, fraction):
    if not sorted_values:
        return 0.0
    index = min(int(len(sorted_values) * fraction), len(sorted_values) - 1)
    return sorted_values[index]


def main():
    path = sys.argv[1] if len(sys.argv) > 1 else r"experiments\baseline\runs.csv"
    header = (
        "timestamp,app_version,mode,thread_count,queue_capacity,in_flight_limit,"
        "request_id,phone_model,android_version,frame_arrived_ns,service_received_ns,"
        "inference_started_ns,inference_finished_ns,result_received_ns,displayed_ns,"
        "ipc_ms,end_to_end_ms,detection_ms,liveness_ms,recognition_ms,heavy_stage_ms,"
        "faces,liveness_stable,identity_name,similarity,status,error"
    )
    with open(path, encoding="utf-8", newline="") as handle:
        first = handle.readline()
        handle.seek(0)
        if first.startswith("timestamp,"):
            rows = list(csv.DictReader(handle))
        else:
            reader = csv.reader(handle)
            rows = [dict(zip(header.split(","), line)) for line in reader]

    ok = [row for row in rows if row.get("status") == "success"]
    errors = [row for row in rows if row.get("status") != "success"]

    print("file:", path)
    print("rows:", len(rows), "success:", len(ok), "errors:", len(errors))
    if ok:
        print(
            "config:",
            ok[0].get("mode"),
            "threads=" + ok[0].get("thread_count"),
            "queue=" + ok[0].get("queue_capacity"),
        )
    if errors:
        from collections import Counter

        print("error codes:", dict(Counter(row.get("status") for row in errors)))

    columns = [
        "detection_ms",
        "liveness_ms",
        "recognition_ms",
        "heavy_stage_ms",
        "end_to_end_ms",
    ]
    for column in columns:
        values = sorted(
            float(row[column])
            for row in ok
            if row.get(column)
        )
        if not values:
            continue
        print(
            f"{column}: n={len(values)} "
            f"mean={round(statistics.mean(values), 1)} "
            f"p50={round(percentile(values, 0.5), 1)} "
            f"p95={round(percentile(values, 0.95), 1)}"
        )


if __name__ == "__main__":
    main()
