#!/usr/bin/env python3
import json
import re
import sys
from pathlib import Path

directory = Path(sys.argv[1])
samples = sorted((path for path in directory.glob("room-*.txt") if re.fullmatch(r"room-\d+\.txt", path.name)), key=lambda path: int(path.stem.split("-")[-1]))
if len(samples) < 2:
    raise SystemExit("Insufficient memory samples")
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
summary = {"samples": len(samples), "peak_pss_kib": max(memory),
           "initial_pss_kib": memory[0], "final_pss_kib": memory[-1],
           "load": load, "errors": errors}
(directory / "summary.json").write_text(json.dumps(summary, indent=2))
print(json.dumps(summary, indent=2))
raise SystemExit(int(bool(errors)))
