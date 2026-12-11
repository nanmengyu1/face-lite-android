import csv
import glob
import os
import statistics


def percentile(sorted_values, fraction):
    if not sorted_values:
        return 0.0
    index = min(int(len(sorted_values) * fraction), len(sorted_values) - 1)
    return sorted_values[index]


def main():
    base = "experiments/baseline"
    paths = [
        "runs_single_1t.csv",
        "runs_single_2t.csv",
        "runs_single_4t.csv",
        "runs_single_2t_q8.csv",
        "runs_dual_2t.csv",
    ]
    header = (
        "timestamp,app_version,mode,thread_count,queue_capacity,in_flight_limit,"
        "request_id,phone_model,android_version,frame_arrived_ns,service_received_ns,"
        "inference_started_ns,inference_finished_ns,result_received_ns,displayed_ns,"
        "ipc_ms,end_to_end_ms,detection_ms,liveness_ms,recognition_ms,heavy_stage_ms,"
        "faces,liveness_stable,identity_name,similarity,status,error"
    )
    out = []
    for name in paths:
        path = os.path.join(base, name)
        with open(path, encoding="utf-8", newline="") as handle:
            first = handle.readline()
            handle.seek(0)
            if first.startswith("timestamp,"):
                rows = list(csv.DictReader(handle))
            else:
                rows = [dict(zip(header.split(","), line)) for line in csv.reader(handle)]
        ok = [r for r in rows if r.get("status") == "success"]
        dropped = sum(1 for r in rows if r.get("status") == "error_2")
        failures = sum(1 for r in rows if r.get("status") not in ("", "success"))
        if not ok:
            continue
        mode = ok[0]["mode"]
        threads = ok[0]["thread_count"]
        queue = ok[0]["queue_capacity"]

        def stats(column):
            values = sorted(float(r[column]) for r in ok if r.get(column))
            if not values:
                return (0, 0, 0, 0)
            return (
                len(values),
                round(statistics.mean(values), 1),
                round(percentile(values, 0.5), 1),
                round(percentile(values, 0.95), 1),
            )

        n, det_mean, det_p50, det_p95 = stats("detection_ms")
        _, e2e_mean, e2e_p50, e2e_p95 = stats("end_to_end_ms")
        _, rec_mean, rec_p50, rec_p95 = stats("recognition_ms")
        out.append(
            {
                "config": f"{mode}-{threads}t-q{queue}",
                "samples": len(ok),
                "dropped": dropped,
                "failed": failures,
                "detection_mean_ms": det_mean,
                "detection_p95_ms": det_p95,
                "recognition_mean_ms": rec_mean,
                "recognition_p95_ms": rec_p95,
                "end_to_end_mean_ms": e2e_mean,
                "end_to_end_p50_ms": e2e_p50,
                "end_to_end_p95_ms": e2e_p95,
            }
        )

    os.makedirs(base, exist_ok=True)
    out_path = os.path.join(base, "summary.csv")
    fields = list(out[0].keys())
    with open(out_path, "w", encoding="utf-8", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=fields)
        writer.writeheader()
        writer.writerows(out)
    print("summary written:", out_path)
    for row in out:
        print(row)


if __name__ == "__main__":
    main()
