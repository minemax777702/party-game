#!/usr/bin/env bash
set -euo pipefail
mkdir -p performance-results
samples="${PERFORMANCE_SAMPLES:-12}"
interval="${PERFORMANCE_INTERVAL:-5}"
[[ "$samples" =~ ^[1-9][0-9]*$ && "$interval" =~ ^[1-9][0-9]*$ ]]
adb install -r android/host/build/outputs/apk/debug/*.apk
adb shell am force-stop partygame.host
adb shell am start -W -n partygame.host/.MainActivity > performance-results/startup.txt
sleep 10
adb shell uiautomator dump /sdcard/party-window.xml >/dev/null
adb pull /sdcard/party-window.xml performance-results/window.xml >/dev/null
coordinates=$(python3 - <<'PY'
import re
import xml.etree.ElementTree as ET
for node in ET.parse("performance-results/window.xml").iter("node"):
    if node.get("text") == "Создать комнату" and node.get("enabled") == "true":
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
        print((x1+x2)//2, (y1+y2)//2)
        break
else:
    raise SystemExit("Create room button not found")
PY
)
adb shell input tap $coordinates
address=$(adb shell ip -4 addr show wlan0 | tr -d '\r' | awk '/inet / {split($2,a,"/");print a[1];exit}')
[[ -n "$address" ]]
# Server binds to the Wi-Fi address, not loopback; execute HTTP through emulator shell.
for attempt in $(seq 1 20); do
  if adb shell "printf 'GET /api/state HTTP/1.1\\r\\nHost: $address:8080\\r\\nConnection: close\\r\\n\\r\\n' | toybox nc -w 2 $address 8080" > performance-results/room-state.txt && grep -q '"protocolVersion":1' performance-results/room-state.txt; then break; fi
  sleep 1
done
grep -q '"protocolVersion":1' performance-results/room-state.txt
adb shell dumpsys batterystats partygame.host > performance-results/battery-before.txt
python3 scripts/load-test.py "http://$address:8080" --adb --requests 100 --workers 8 > performance-results/load.json &
load_pid=$!
for sample in $(seq 1 "$samples"); do
  {
    date -u +%FT%TZ
    adb shell pidof partygame.host
    adb shell dumpsys meminfo partygame.host
    adb shell dumpsys cpuinfo
    adb shell dumpsys power
  } > "performance-results/room-${sample}.txt"
  sleep "$interval"
done
wait "$load_pid"
adb shell dumpsys batterystats partygame.host > performance-results/battery-after.txt
adb logcat -d -s AndroidRuntime:E > performance-results/android-errors.txt
