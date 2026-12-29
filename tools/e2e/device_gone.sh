#!/usr/bin/env bash
# Succeeds only when the process of a started emulator has ended by itself. No app can do that from the inside, so such a
# run says nothing about the apps. A device that hangs, restarts or answers wrongly still exists: that is a normal failure.
set -euo pipefail
gone=1
for port in "$@"; do
  pid=$(cat "/tmp/emulator-$port.pid")
  if [[ -z "$(tr -d '\0' 2>/dev/null <"/proc/$pid/cmdline")" ]]; then echo "The emulator on port $port stopped by itself"; gone=0; fi
done
exit "$gone"
