#!/usr/bin/env bash
set -euo pipefail
mkdir -p performance-results
samples="${PERFORMANCE_SAMPLES:-60}"
interval="${PERFORMANCE_INTERVAL:-5}"
[[ "$samples" =~ ^[1-9][0-9]*$ && "$interval" =~ ^[1-9][0-9]*$ ]]
adb install -r android/host/build/outputs/apk/debug/*.apk
adb shell wm size 1080x1920
adb shell wm density 320
adb shell pm grant partygame.host android.permission.POST_NOTIFICATIONS || true
adb shell am force-stop partygame.host
# Prevent asynchronous release prompts from interrupting the benchmark on debug builds.
adb shell am start -W -n partygame.host/.MainActivity \
  --ez partygame.host.SKIP_AUTOMATIC_UPDATES true > performance-results/startup.txt
find_control() {
  local target="$1"
  for attempt in $(seq 1 15); do
    adb shell uiautomator dump /sdcard/party-window.xml >/dev/null || continue
    adb pull /sdcard/party-window.xml performance-results/window.xml >/dev/null
    local dismiss
    dismiss=$(python3 - <<'PY'
import re
import xml.etree.ElementTree as ET
for node in ET.parse("performance-results/window.xml").iter("node"):
    if node.get("package") == "partygame.host" and node.get("text", "").upper() == "ПОЗЖЕ":
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
        print((x1+x2)//2, (y1+y2)//2)
        break
PY
)
    if [[ -n "$dismiss" ]]; then
      adb shell input tap $dismiss
      sleep 1
      continue
    fi
    if python3 - "$target" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET
for node in ET.parse("performance-results/window.xml").iter("node"):
    if node.get("enabled") != "true" or node.get("package") != "partygame.host":
        continue
    if (sys.argv[1] == "name" and node.get("class") == "android.widget.EditText") or node.get("text") == sys.argv[1]:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
        if x2 > x1 and y2 > y1:
            print((x1+x2)//2, (y1+y2)//2)
            sys.exit(0)
sys.exit(1)
PY
    then return 0; fi
    sleep 2
  done
  adb exec-out screencap -p > performance-results/window.png
  adb logcat -d > performance-results/ui-failure-logcat.txt
  python3 -c 'import xml.etree.ElementTree as ET; print([(n.get("package"), n.get("class"), n.get("text")) for n in ET.parse("performance-results/window.xml").iter("node")])' >&2
  return 1
}
coordinates=$(find_control name)
adb shell input tap $coordinates
adb shell input text PerformanceHost
adb shell input keyevent 66
adb shell input keyevent 111
sleep 2
coordinates=$(find_control "Создать комнату")
adb shell input tap $coordinates
address=""
# Server binds to the Wi-Fi address, not loopback; execute HTTP through emulator shell.
for attempt in $(seq 1 60); do
  address=$(adb shell ip -4 addr show wlan0 | tr -d '\r' | awk '/inet / {split($2,a,"/");print a[1];exit}')
  if (( attempt == 10 || attempt == 30 )); then
    adb shell uiautomator dump /sdcard/party-window.xml >/dev/null || true
    adb pull /sdcard/party-window.xml performance-results/window.xml >/dev/null
    retry_coordinates=$(python3 - <<'PY'
import re
import xml.etree.ElementTree as ET
for node in ET.parse("performance-results/window.xml").iter("node"):
    if node.get("package") == "partygame.host" and node.get("enabled") == "true" and node.get("text") == "Создать комнату":
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
        if x2 > x1 and y2 > y1:
            print((x1+x2)//2, (y1+y2)//2)
            break
PY
)
    if [[ -n "$retry_coordinates" ]]; then adb shell input tap $retry_coordinates; fi
  fi
  if [[ -z "$address" ]]; then sleep 1; continue; fi
  if adb shell "printf 'GET /api/state HTTP/1.1\\r\\nHost: $address:8080\\r\\nConnection: close\\r\\n\\r\\n' | toybox nc -w 2 $address 8080" > performance-results/room-state.txt && grep -q '"protocolVersion":1' performance-results/room-state.txt; then break; fi
  sleep 1
done
if ! grep -q '"protocolVersion":1' performance-results/room-state.txt; then
  adb shell dumpsys activity services partygame.host > performance-results/services.txt
  adb shell ip -4 addr show > performance-results/interfaces.txt
  adb shell dumpsys connectivity > performance-results/connectivity.txt
  adb logcat -d > performance-results/startup-logcat.txt
  adb exec-out screencap -p > performance-results/startup-failure.png
  adb shell uiautomator dump /sdcard/party-window.xml >/dev/null || true
  adb pull /sdcard/party-window.xml performance-results/failure-window.xml || true
  python3 -c 'import xml.etree.ElementTree as ET; print([(n.get("class"), n.get("text")) for n in ET.parse("performance-results/failure-window.xml").iter("node")])' >&2 || true
  grep -Ei "partygame|BindException|FATAL EXCEPTION" performance-results/startup-logcat.txt | tail -80 >&2 || true
  exit 1
fi
adb logcat -c
adb shell dumpsys batterystats partygame.host > performance-results/battery-before.txt
python3 scripts/load-test.py "http://$address:8080" --adb --requests 100 --workers 8 > performance-results/load.json &
load_pid=$!
for sample in $(seq 1 "$samples"); do
  if (( sample > 12 && sample % 12 == 0 )); then
    python3 scripts/load-test.py "http://$address:8080" --adb --requests 24 --workers 4 > "performance-results/load-periodic-${sample}.json"
  fi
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
python3 scripts/websocket-test.py "$address" > performance-results/websocket.json
cat performance-results/websocket.json
python3 scripts/command-test.py "$address" > performance-results/commands.json
cat performance-results/commands.json
adb shell dumpsys batterystats partygame.host > performance-results/battery-after.txt
# Exercise a real Wi-Fi interruption on the emulator, without changing room data.
adb shell svc wifi disable
sleep 5
adb shell svc wifi enable
recovery_started=$SECONDS
recovered=false
for attempt in $(seq 1 60); do
  address=$(adb shell ip -4 addr show wlan0 | tr -d '\r' | awk '/inet / {split($2,a,"/");print a[1];exit}')
  if [[ -n "$address" ]] && adb shell "printf 'GET /api/state HTTP/1.1\\r\\nHost: $address:8080\\r\\nConnection: close\\r\\n\\r\\n' | toybox nc -w 2 $address 8080" > performance-results/recovered-state.txt && grep -q '"protocolVersion":1' performance-results/recovered-state.txt; then
    recovered=true
    break
  fi
  sleep 1
done
[[ "$recovered" == true ]]
python3 - "$((SECONDS-recovery_started))" <<'PYTHON'
import json
import sys
from pathlib import Path
directory = Path("performance-results")
def state(name):
    return json.loads((directory / name).read_bytes().split(b"\r\n\r\n", 1)[1])
before = state("room-state.txt")
after = state("recovered-state.txt")
preserved = before["code"] == after["code"]
players_preserved = {p["id"] for p in before["players"]} == {p["id"] for p in after["players"]}
result = {"recovery_seconds": int(sys.argv[1]), "invitation_preserved": preserved,
          "players_preserved": players_preserved,
          "same_room_id": before["roomId"] == after["roomId"]}
(directory / "network-recovery.json").write_text(json.dumps(result, indent=2))
print(json.dumps(result))
if not preserved or not players_preserved:
    raise SystemExit("Room invitation or player identities changed after Wi-Fi recovery")
PYTHON
# Open the real TV web client in the emulator browser, not a mocked API.
adb shell am start -W -a android.intent.action.VIEW -d "http://$address:8080/" > performance-results/browser-startup.txt
browser_ready=false
for attempt in $(seq 1 30); do
  if adb shell uiautomator dump /sdcard/party-browser.xml >/dev/null; then
    adb pull /sdcard/party-browser.xml performance-results/browser-window.xml >/dev/null
    if python3 - <<'PYTHON'
import xml.etree.ElementTree as ET
nodes = list(ET.parse("performance-results/browser-window.xml").iter("node"))
texts = {node.get("text", "").strip() for node in nodes}
raise SystemExit(0 if any(text.rstrip(".").strip() == "Игровая комната" for text in texts) and "В сети" in texts else 1)
PYTHON
    then
      browser_ready=true
      break
    fi
  fi
  sleep 2
done
adb exec-out screencap -p > performance-results/browser.png
if [[ "$browser_ready" != true ]]; then
  cat performance-results/browser-startup.txt >&2
  python3 -c 'import xml.etree.ElementTree as ET; print([(n.get("package"), n.get("text"), n.get("content-desc")) for n in ET.parse("performance-results/browser-window.xml").iter("node")])' >&2 || true
  exit 1
fi
printf '{"tv_rendered":true,"connected":true}\n' > performance-results/browser.json
adb logcat -d -s AndroidRuntime:E > performance-results/android-errors.txt
python3 scripts/check-performance.py performance-results
