#!/usr/bin/env python3
import argparse
import concurrent.futures
import json
import statistics
import subprocess
import shlex
import time
import urllib.request
from urllib.parse import urlsplit

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("url")
    parser.add_argument("--adb", action="store_true")
    parser.add_argument("--requests", type=int, default=120)
    parser.add_argument("--workers", type=int, default=8)
    args = parser.parse_args()
    url = urlsplit(args.url)
    if url.scheme != "http" or not url.hostname or url.port != 8080 or url.path not in ("", "/"):
        parser.error("Use the local Party Game HTTP address on port 8080")
    if not 1 <= args.requests <= 150 or not 1 <= args.workers <= 32:
        parser.error("Requests: 1–150; workers: 1–32")
    def request(index):
        start = time.monotonic()
        try:
            if args.adb:
                payload = f"GET /api/state HTTP/1.1\r\nHost: {url.hostname}:8080\r\nConnection: close\r\n\r\n"
                command = f"printf %s {shlex.quote(payload)} | toybox nc -w 4 {shlex.quote(url.hostname)} 8080"
                raw = subprocess.check_output(["adb", "shell", command], timeout=6)
                headers, body = raw.split(b"\r\n\r\n", 1)
                if b" 200 " not in headers.splitlines()[0]:
                    raise ValueError(headers.splitlines()[0].decode())
                state = json.loads(body)
            else:
                with urllib.request.urlopen(args.url.rstrip("/") + "/api/state", timeout=5) as response:
                    state = json.load(response)
            if state.get("protocolVersion") != 1 or state.get("type") != "state":
                raise ValueError("Invalid state")
            return (time.monotonic() - start) * 1000, None
        except Exception as error:
            return (time.monotonic() - start) * 1000, str(error)
    start = time.monotonic()
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as executor:
        results = list(executor.map(request, range(args.requests)))
    elapsed = time.monotonic() - start
    latencies = sorted(duration for duration, error in results if error is None)
    failures = [error for _, error in results if error is not None]
    print(json.dumps({
        "requests": args.requests, "workers": args.workers,
        "success": len(latencies), "failures": failures,
        "requests_per_second": round(len(latencies) / elapsed, 2),
        "median_ms": round(statistics.median(latencies), 2) if latencies else None,
        "p95_ms": round(latencies[(95 * len(latencies) + 99) // 100 - 1], 2) if latencies else None,
        "max_ms": round(max(latencies), 2) if latencies else None
    }, indent=2))
    return int(bool(failures))

if __name__ == "__main__":
    raise SystemExit(main())
