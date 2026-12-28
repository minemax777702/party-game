#!/usr/bin/env bash
set -euo pipefail
mkdir -p performance-results
adb install -r android/host/build/outputs/apk/debug/*.apk
adb shell am start -W -n partygame.host/.MainActivity > performance-results/startup.txt
sleep 10
for sample in $(seq 1 12); do
  {
    date -u +%FT%TZ
    adb shell dumpsys meminfo partygame.host
    adb shell dumpsys cpuinfo
  } > "performance-results/idle-${sample}.txt"
  sleep 5
done
adb logcat -d -s AndroidRuntime:E > performance-results/android-errors.txt
