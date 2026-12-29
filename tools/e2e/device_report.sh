#!/usr/bin/env bash
# After a failure: did the emulators themselves stop, and why? Without this a vanished device looks like a fault of the apps.
set -uo pipefail
"$ANDROID_HOME/emulator/emulator" -version 2>/dev/null | head -1
timeout 20 adb devices
pgrep -a qemu-system | cut -c1-80 || echo "No emulator is running"
free -m
for log in /tmp/emulator-*.log; do
  test -f "$log" || continue
  echo "== $log"; grep -viE 'token|password' "$log" | tail -40 | cut -c1-300
done
sudo dmesg 2>/dev/null | grep -iE 'out of memory|oom-|killed process|segfault|qemu' | tail -20
exit 0
