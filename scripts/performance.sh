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
adb shell dumpsys batterystats partygame.host > performance-results/battery-before.txt
for sample in $(seq 1 "$samples"); do
  {
    date -u +%FT%TZ
    adb shell pidof partygame.host
    adb shell dumpsys meminfo partygame.host
    adb shell dumpsys cpuinfo
    adb shell dumpsys power
  } > "performance-results/idle-${sample}.txt"
  sleep "$interval"
done
adb shell dumpsys batterystats partygame.host > performance-results/battery-after.txt
adb logcat -d -s AndroidRuntime:E > performance-results/android-errors.txt
