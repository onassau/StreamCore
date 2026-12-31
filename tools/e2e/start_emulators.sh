#!/usr/bin/env bash
# Boots isolated devices, two unless the ports are named. API 34 also exercises package visibility and foreground-service types.
set -euo pipefail
ports=("${@:-5554}"); test $# -gt 0 || ports=(5554 5556)
image='system-images;android-34;default;x86_64'
bin="$ANDROID_HOME/cmdline-tools/latest/bin"
# Both tools must agree on the location; their defaults differ between runner images.
export ANDROID_AVD_HOME="${ANDROID_AVD_HOME:-$HOME/.android/avd}"
mkdir -p "$ANDROID_AVD_HOME"
yes 2>/dev/null | "$bin/sdkmanager" --sdk_root="$ANDROID_HOME" 'emulator' 'platform-tools' "$image" >/dev/null || true
test -d "$ANDROID_HOME/system-images/android-34/default/x86_64"
for port in "${ports[@]}"; do
  # A second start in the same run begins with new, empty devices.
  if [[ -f "/tmp/emulator-$port.pid" ]]; then
    kill -9 "$(cat "/tmp/emulator-$port.pid")" 2>/dev/null || true
    timeout 60 bash -c "while adb devices | grep -q emulator-$port; do sleep 1; done"
  fi
  echo no | "$bin/avdmanager" create avd --force -n "e2e$port" -k "$image" -d pixel_4 >/dev/null
  nohup "$ANDROID_HOME/emulator/emulator" -avd "e2e$port" -port "$port" -no-window -no-audio -no-boot-anim \
    -no-snapshot -gpu swangle -camera-back none -memory 3072 -cores 2 >"/tmp/emulator-$port.log" 2>&1 &
  echo $! >"/tmp/emulator-$port.pid"
done
for port in "${ports[@]}"; do
  device="emulator-$port"
  timeout 420 bash -c "until [[ \"\$(adb -s $device shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')\" == 1 ]]; do sleep 3; done" \
    || { tail -40 "/tmp/emulator-$port.log"; exit 1; }
  for s in window_animation_scale transition_animation_scale animator_duration_scale; do adb -s "$device" shell settings put global "$s" 0; done
  adb -s "$device" shell input keyevent 82
done
# Now and then the network of a fresh emulator does not work: everything that goes to it over adb arrives, and nothing that
# it sends itself. Mesh and downloads then wait for a network, as they should, and the test says nothing about the apps.
# So look whether the device reaches this computer (the adb server), and switch its network off and on when it does not.
adb start-server
for port in "${ports[@]}"; do
  device="emulator-$port"; reached=
  for try in 1 2 3 4 5; do
    if (( try > 1 )); then
      echo "$device does not reach this computer: its network goes off and on (attempt $try)"
      adb -s "$device" shell 'svc wifi disable; svc data disable; sleep 3; svc data enable; svc wifi enable'
    fi
    for _ in {1..10}; do
      if adb -s "$device" shell 'nc -w 3 10.0.2.2 5037 </dev/null >/dev/null 2>&1'; then reached=yes; break 2; fi
      sleep 3
    done
  done
  [[ -n "$reached" ]] || { echo "$device has no working network"; adb -s "$device" shell dumpsys connectivity | grep -E 'Active default|NetworkAgentInfo' | cut -c1-300; exit 1; }
  echo "$device reaches this computer"
done
adb devices
