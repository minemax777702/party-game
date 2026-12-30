#!/usr/bin/env python3
import concurrent.futures
import json
import shlex
import statistics
import subprocess
import sys
import time
import uuid

address = sys.argv[1]
origin = f"http://{address}:8080"

def request(payload=None, expected_status=200):
    body = json.dumps(payload, ensure_ascii=True) if payload is not None else ""
    headers = [f"Host: {address}:8080", "Connection: close"]
    if payload is not None:
        headers += [f"Origin: {origin}", "Content-Type: application/json",
                    f"Content-Length: {len(body.encode())}"]
    method = "POST /api/command" if payload is not None else "GET /api/state"
    raw_request = method + " HTTP/1.1\r\n" + "\r\n".join(headers) + "\r\n\r\n" + body
    shell = f"printf %s {shlex.quote(raw_request)} | toybox nc -w 4 {shlex.quote(address)} 8080"
    raw = subprocess.check_output(["adb", "shell", shell], timeout=8)
    head, body = raw.split(b"\r\n\r\n", 1)
    if int(head.splitlines()[0].split()[1]) != expected_status:
        raise RuntimeError(head.splitlines()[0].decode())
    result = json.loads(body)
    if result.get("protocolVersion") != 1:
        raise RuntimeError("Protocol mismatch")
    return result

def command(action, **fields):
    return request(dict(action=action, protocolVersion=1, commandId=uuid.uuid4().hex, **fields))

def main():
    initial = request()
    sessions = []
    timings = []
    try:
        for index in range(4):
            payload = dict(action="join", protocolVersion=1, commandId=uuid.uuid4().hex,
                           code=initial["code"], name=f"LoadPlayer{index}", avatar=index)
            joined = request(payload)
            sessions.append({key: joined[key] for key in ("id", "token")})
            if index == 0:
                repeated = request(payload)
                if any(repeated[key] != joined[key] for key in ("id", "token")):
                    raise RuntimeError("Duplicate join created another session")
        identity = sessions[0]
        for fields in (dict(action="history", **identity),
                       dict(action="lock", locked=True, **identity),
                       dict(action="reconnect", id=identity["id"], token="0"*64),
                       dict(action="reconnect", protocolVersion=999, **identity)):
            payload = dict(protocolVersion=1, commandId=uuid.uuid4().hex)
            payload.update(fields)
            rejected = request(payload, expected_status=400)
            if not rejected.get("errorCode"):
                raise RuntimeError("Missing structured error code")
        def reconnect(identity):
            payload = dict(action="reconnect", protocolVersion=1, commandId=uuid.uuid4().hex, **identity)
            start = time.monotonic()
            for _ in range(2):
                result = request(payload)
                if result.get("ok") is not True or result["state"]["roomId"] != initial["roomId"]:
                    raise RuntimeError("Reconnect failed")
            return (time.monotonic() - start) * 500
        with concurrent.futures.ThreadPoolExecutor(max_workers=4) as executor:
            for _ in range(5):
                timings.extend(executor.map(reconnect, sessions))
        print(json.dumps({"players": len(sessions), "reconnect_requests": len(timings)*2,
                          "median_pair_average_ms": statistics.median(timings)}))
    finally:
        for identity in sessions:
            command("leave", **identity)
    final = request()
    if final["roomId"] != initial["roomId"] or len(final["players"]) != len(initial["players"]):
        raise RuntimeError("Room membership changed after cleanup")

if __name__ == "__main__":
    main()
