#!/usr/bin/env python3
import argparse
import base64
import concurrent.futures
import hashlib
import json
import os
import shlex
import struct
import subprocess
import time

def probe(address):
    key = base64.b64encode(os.urandom(16)).decode()
    request = (f"GET / HTTP/1.1\r\nHost: {address}:8081\r\n"
               f"Origin: http://{address}:8080\r\nUpgrade: websocket\r\n"
               f"Connection: Upgrade\r\nSec-WebSocket-Key: {key}\r\n"
               "Sec-WebSocket-Version: 13\r\n\r\n")
    command = f"printf %s {shlex.quote(request)}; sleep 5"
    remote = f"({command}) | toybox nc -w 4 {shlex.quote(address)} 8081"
    process = subprocess.Popen(["adb", "shell", "-T", remote], stdout=subprocess.PIPE)
    try:
        raw, _ = process.communicate(timeout=12)
    except subprocess.TimeoutExpired:
        process.kill()
        raw, _ = process.communicate()
    headers, frame = raw.split(b"\r\n\r\n", 1)
    expected = base64.b64encode(hashlib.sha1((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").encode()).digest())
    if b" 101 " not in headers.splitlines()[0] or expected not in headers:
        raise ValueError("Invalid WebSocket handshake")
    state = None
    while len(frame) >= 2:
        opcode = frame[0] & 15
        size, offset = frame[1] & 127, 2
        if frame[1] & 128:
            raise ValueError("Unexpected masked server frame")
        if size == 126:
            size, offset = struct.unpack("!H", frame[2:4])[0], 4
        elif size == 127:
            size, offset = struct.unpack("!Q", frame[2:10])[0], 10
        if len(frame) < offset + size:
            raise ValueError("Truncated server frame")
        payload = frame[offset:offset + size]
        if opcode == 8:
            raise ValueError(f"Server closed connection: {payload!r}")
        if opcode == 1:
            state = json.loads(payload)
            break
        frame = frame[offset + size:]
    if state is None:
        raise ValueError("No snapshot received")
    if state.get("type") != "state" or state.get("protocolVersion") != 1:
        raise ValueError("Invalid snapshot")
    return state["roomId"]

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("address")
    args = parser.parse_args()
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as executor:
        first = list(executor.map(probe, [args.address] * 8))
        second = list(executor.map(probe, [args.address] * 8))
    if len(set(first + second)) != 1:
        raise SystemExit("Room changed during reconnect")
    print(json.dumps({"connections": 16, "parallel": 8, "reconnected": 8, "room_preserved": True}))

if __name__ == "__main__":
    main()
