#!/usr/bin/env python3
"""
KAYO Stress Tester — DoS Resilience Check
Sends controlled flood traffic to YOUR OWN endpoint to find its breaking point.
NOT for use against third-party systems.
"""
import sys
import json
import time
import argparse
import threading
import statistics
from urllib.request import urlopen, Request
from urllib.error import URLError, HTTPError

def worker(url, results, stop_event, timeout=5):
    # Ensure URL has scheme
    if not url.startswith("http"):
        url = "https://" + url
    while not stop_event.is_set():
        start = time.time()
        try:
            req = Request(url, headers={"User-Agent": "KAYO-StressTest/1.0"})
            with urlopen(req, timeout=timeout) as resp:
                status = resp.status
                resp.read()  # consume body
        except HTTPError as e:
            status = e.code
        except URLError:
            status = 0
        except Exception:
            status = 0
        latency = round((time.time() - start) * 1000)
        # Only count if it actually took time (real network attempt)
        if latency > 0:
            results.append({"status": status, "latency_ms": latency, "ts": time.time()})

def run_stress(url, concurrency=20, duration=30, timeout=5):
    # Normalize URL
    if not url.startswith("http"):
        url = "https://" + url

    # Sanity check — verify URL is reachable before flooding
    print(json.dumps({"status": "checking", "url": url}), flush=True)
    try:
        req = Request(url, headers={"User-Agent": "KAYO-StressTest/1.0"})
        with urlopen(req, timeout=10) as resp:
            baseline_status = resp.status
            resp.read()
    except HTTPError as e:
        baseline_status = e.code
    except Exception as e:
        print(json.dumps({"success": False,
                          "error": f"Cannot reach {url}: {str(e)}. Check URL and try again."}), flush=True)
        return

    print(json.dumps({"status": "starting", "url": url, "baseline_status": baseline_status,
                      "concurrency": concurrency, "duration": duration}), flush=True)

    results = []
    stop_event = threading.Event()
    threads = [threading.Thread(target=worker, args=(url, results, stop_event, timeout), daemon=True)
               for _ in range(concurrency)]

    start_time = time.time()
    for t in threads:
        t.start()

    # Emit progress every 3 seconds
    last_count = 0
    while time.time() - start_time < duration:
        time.sleep(3)
        elapsed = round(time.time() - start_time, 1)
        current = len(results)
        rps = round((current - last_count) / 3, 1)
        last_count = current

        recent = results[-50:] if results else []
        errors = sum(1 for r in recent if r["status"] == 0 or r["status"] >= 500)
        error_rate = round(errors / len(recent) * 100, 1) if recent else 0
        avg_lat = round(statistics.mean(r["latency_ms"] for r in recent), 1) if recent else 0

        print(json.dumps({
            "progress": True,
            "elapsed": elapsed,
            "total_requests": current,
            "rps": rps,
            "error_rate_pct": error_rate,
            "avg_latency_ms": avg_lat
        }), flush=True)

    stop_event.set()
    for t in threads:
        t.join(timeout=2)

    # Final analysis
    total = len(results)
    if total == 0:
        print(json.dumps({"success": False, "error": "No responses received"}), flush=True)
        return

    latencies = [r["latency_ms"] for r in results if r["latency_ms"] > 0]
    statuses = [r["status"] for r in results]
    errors = sum(1 for s in statuses if s == 0 or s >= 500)
    success_rate = round((total - errors) / total * 100, 1)

    # Find breaking point — when error rate exceeded 10%
    breaking_point = None
    window = 20
    for i in range(window, len(results), window):
        chunk = results[i-window:i]
        chunk_errors = sum(1 for r in chunk if r["status"] == 0 or r["status"] >= 500)
        if chunk_errors / window > 0.1:
            elapsed_at_break = chunk[0]["ts"] - start_time
            breaking_point = {
                "at_second": round(elapsed_at_break, 1),
                "error_rate_pct": round(chunk_errors / window * 100, 1)
            }
            break

    result = {
        "success": True,
        "url": url,
        "duration_s": duration,
        "concurrency": concurrency,
        "total_requests": total,
        "rps_avg": round(total / duration, 1),
        "success_rate_pct": success_rate,
        "error_count": errors,
        "latency": {
            "min_ms": min(latencies) if latencies else 0,
            "max_ms": max(latencies) if latencies else 0,
            "avg_ms": round(statistics.mean(latencies), 1) if latencies else 0,
            "p95_ms": round(sorted(latencies)[int(len(latencies) * 0.95)], 1) if latencies else 0,
            "p99_ms": round(sorted(latencies)[int(len(latencies) * 0.99)], 1) if latencies else 0,
        },
        "breaking_point": breaking_point,
        "verdict": (
            "RESILIENT" if success_rate >= 99 else
            "DEGRADED" if success_rate >= 90 else
            "VULNERABLE"
        )
    }

    print(json.dumps({"result": result}), flush=True)

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--url", required=True)
    parser.add_argument("--concurrency", type=int, default=20)
    parser.add_argument("--duration", type=int, default=30)
    parser.add_argument("--timeout", type=int, default=5)
    args = parser.parse_args()
    run_stress(args.url, args.concurrency, args.duration, args.timeout)
