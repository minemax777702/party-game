#!/usr/bin/env python3
import json
import os
import math
import re
import sys
from pathlib import Path

directory = Path(sys.argv[1])
samples = sorted((path for path in directory.glob("room-*.txt") if re.fullmatch(r"room-\d+\.txt", path.name)), key=lambda path: int(path.stem.split("-")[-1]))
if len(samples) != int(os.environ.get("PERFORMANCE_SAMPLES", "60")):
    raise SystemExit("Unexpected memory sample count")
pids = []
memory = []
for sample in samples:
    content = sample.read_text()
    pids.append(content.splitlines()[1].strip())
    match = re.search(r"TOTAL PSS:\s*(\d+)", content)
    if not match:
        raise SystemExit(f"Missing PSS: {sample}")
    memory.append(int(match.group(1)))
load = json.loads((directory / "load.json").read_text())
errors = []
if not pids[0].isdigit() or len(set(pids)) != 1:
    errors.append("Host process restarted or disappeared")
if max(memory) > 250 * 1024:
    errors.append("Peak PSS exceeds 250 MiB")
if memory[-1] - min(memory[len(memory)//2:]) > 32 * 1024:
    errors.append("Late memory growth exceeds 32 MiB")
if load["success"] != load["requests"] or load["failures"]:
    errors.append("HTTP requests failed")
if load["p95_ms"] is None or load["p95_ms"] > 2000:
    errors.append("ADB-inclusive p95 exceeds 2000 ms")
if "FATAL EXCEPTION" in (directory / "android-errors.txt").read_text():
    errors.append("Android runtime crash detected")
periodic = [json.loads(path.read_text()) for path in sorted(directory.glob("load-periodic-*.json"))]
if len(periodic) != max(0, len(samples)//12 - 1):
    errors.append("Periodic workload samples missing")
for index, result in enumerate(periodic, 1):
    if result["success"] != result["requests"] or result["failures"]:
        errors.append(f"Periodic HTTP workload {index} failed")
    if result["p95_ms"] is None or result["p95_ms"] > 2000:
        errors.append(f"Periodic HTTP workload {index} exceeded latency budget")
websocket = json.loads((directory / "websocket.json").read_text())
commands = json.loads((directory / "commands.json").read_text())
if not websocket["room_preserved"] or websocket["connections"] != 16:
    errors.append("WebSocket reconnect regression")
if commands["players"] != 4 or commands["reconnect_requests"] != 40:
    errors.append("Command workload incomplete")
network = json.loads((directory / "network-recovery.json").read_text())
browser = json.loads((directory / "browser.json").read_text())
if not network["invitation_preserved"] or network["recovery_seconds"] > 60:
    errors.append("Network recovery regression")
if not browser["tv_rendered"] or not browser["connected"]:
    errors.append("Browser integration regression")
latency = commands["median_pair_average_ms"]
if not math.isfinite(latency) or latency > 2000 or latency < 0:
    errors.append("Command latency regression")
summary = {"network": network, "browser": browser, "periodic_load": periodic, "websocket": websocket, "commands": commands,
           "samples": len(samples), "peak_pss_kib": max(memory),
           "initial_pss_kib": memory[0], "final_pss_kib": memory[-1],
           "load": load, "errors": errors}
(directory / "summary.json").write_text(json.dumps(summary, indent=2))
print(json.dumps(summary, indent=2))
raise SystemExit(int(bool(errors)))
