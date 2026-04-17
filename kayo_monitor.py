#!/usr/bin/env python3
"""
KAYO Uptime Monitor — Real-time observability
Polls your endpoint continuously, detects anomalies, alerts on degradation.
"""
import sys
import json
import time
import argparse
import statistics
from urllib.request import urlopen, Request
from urllib.error import URLError, HTTPError

def probe(url, timeout=8):
    if not url.startswith("http"):
        url = "https://" + url
    start = time.time()
    try:
        req = Request(url, headers={"User-Agent": "KAYO-Monitor/1.0"})
        with urlopen(req, timeout=timeout) as resp:
            status = resp.status
            content_length = len(resp.read())
    except HTTPError as e:
        status = e.code
        content_length = 0
    except Exception as e:
        return {"status": 0, "latency_ms": round((time.time() - start) * 1000),
                "error": str(e), "ts": time.time()}
    return {
        "status": status,
        "latency_ms": round((time.time() - start) * 1000),
        "content_length": content_length,
        "ts": time.time(),
        "error": None
    }

def run_monitor(url, interval=30, baseline_probes=3, timeout=8):
    # Normalize URL
    if not url.startswith("http"):
        url = "https://" + url

    print(json.dumps({"status": "establishing_baseline", "url": url,
                      "probes": baseline_probes}), flush=True)

    # Establish baseline with quick probes (5s apart, not full interval)
    baseline_latencies = []
    baseline_statuses = []
    for i in range(baseline_probes):
        r = probe(url, timeout)
        if r["status"] > 0:
            baseline_latencies.append(r["latency_ms"])
            baseline_statuses.append(r["status"])
        print(json.dumps({"baseline_probe": i + 1, "total": baseline_probes,
                          "latency_ms": r["latency_ms"], "status": r["status"]}), flush=True)
        if i < baseline_probes - 1:
            time.sleep(5)  # 5s between baseline probes, not full interval

    if not baseline_latencies:
        print(json.dumps({"success": False, "error": "Could not reach URL during baseline"}), flush=True)
        return

    baseline_avg = statistics.mean(baseline_latencies)
    baseline_status = max(set(baseline_statuses), key=baseline_statuses.count)

    print(json.dumps({
        "status": "monitoring",
        "baseline_latency_ms": round(baseline_avg, 1),
        "baseline_status": baseline_status,
        "interval_s": interval
    }), flush=True)

    probe_count = 0
    consecutive_failures = 0

    while True:
        time.sleep(interval)
        r = probe(url, timeout)
        probe_count += 1

        # Determine health
        is_down = r["status"] == 0 or r["status"] >= 500
        is_slow = r["latency_ms"] > baseline_avg * 3 and r["latency_ms"] > 1000
        is_degraded = r["status"] in [429, 503, 502, 504]
        status_changed = r["status"] != baseline_status and r["status"] > 0

        if is_down:
            consecutive_failures += 1
        else:
            consecutive_failures = 0

        # Build event
        event = {
            "probe": probe_count,
            "ts": r["ts"],
            "time": time.strftime("%I:%M:%S %p"),
            "status": r["status"],
            "latency_ms": r["latency_ms"],
            "baseline_ms": round(baseline_avg, 1),
            "health": "down" if is_down else "degraded" if (is_slow or is_degraded) else "healthy",
            "alert": None
        }

        # Generate alerts
        if consecutive_failures >= 2:
            event["alert"] = {
                "type": "endpoint_down",
                "severity": "critical",
                "message": f"Endpoint unreachable for {consecutive_failures} consecutive probes. Possible DoS attack or outage.",
                "consecutive_failures": consecutive_failures
            }
        elif is_slow:
            slowdown = round(r["latency_ms"] / baseline_avg, 1)
            event["alert"] = {
                "type": "latency_spike",
                "severity": "high",
                "message": f"Response time {r['latency_ms']}ms — {slowdown}x above baseline ({round(baseline_avg)}ms). Possible traffic flood.",
                "slowdown_factor": slowdown
            }
        elif is_degraded:
            event["alert"] = {
                "type": "server_degraded",
                "severity": "high",
                "message": f"Server returned {r['status']} — rate limiting or overload detected.",
                "status_code": r["status"]
            }
        elif status_changed:
            event["alert"] = {
                "type": "status_changed",
                "severity": "medium",
                "message": f"Status changed from {baseline_status} to {r['status']}.",
                "from": baseline_status,
                "to": r["status"]
            }

        print(json.dumps({"event": event}), flush=True)

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--url", required=True)
    parser.add_argument("--interval", type=int, default=30)
    parser.add_argument("--baseline-probes", type=int, default=5)
    parser.add_argument("--timeout", type=int, default=8)
    args = parser.parse_args()
    run_monitor(args.url, args.interval, args.baseline_probes, args.timeout)
