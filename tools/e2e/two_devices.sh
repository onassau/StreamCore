#!/usr/bin/env bash
# Test builds of the four apps on two devices. Usage: two_devices.sh build <checkouts> <apks>, then
# two_devices.sh run <checkouts> <apks> <report> with the emulators of start_emulators.sh.
set -euo pipefail
step=${1:?build or run}; set=${2:?checkouts}; apks=${3:?folder for the APKs}
debug() { printf '%s\n' "$set/$1/app/build/outputs/apk/debug/app-debug.apk"; }
tests() { printf '%s\n' "$set/$1/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"; }
if [[ "$step" == build ]]; then
  work=$(mktemp -d); trap 'rm -rf "$work"' EXIT; mkdir -p "$apks"
  # Only a rate-limited dependency download is retried; every other failure stops at once.
  for app in core mesh companion offline; do
    tasks=(:app:assembleDebug); if [[ "$app" == core || "$app" == mesh ]]; then tasks+=(:app:assembleDebugAndroidTest); fi
    for attempt in 1 2 3 4; do
      if gradle -p "$set/$app" "${tasks[@]}" 2>&1 | tee "$work/build.log"; then break; fi
      test "$attempt" -lt 4
      grep -q 'status code 429' "$work/build.log"
      sleep $((attempt * 60))
    done
  done
  gradle --stop
  # Released apps have independent keys. The stranger signs copies with the right package name.
  export KEY_PASSWORD; KEY_PASSWORD=$(openssl rand -hex 16)
  for who in mesh companion offline stranger; do
    keytool -genkeypair -keystore "$work/$who.p12" -storetype PKCS12 -alias e2e -keyalg RSA -keysize 2048 -validity 2 \
      -dname "CN=Throwaway $who" -storepass:env KEY_PASSWORD
  done
  resign() { "$ANDROID_HOME/build-tools/35.0.0/apksigner" sign --ks "$work/$1.p12" --ks-type PKCS12 --ks-key-alias e2e \
    --ks-pass env:KEY_PASSWORD --out "$apks/$2.apk" "$3"; }
  cp "$(debug core)" "$apks/core.apk"; cp "$(tests core)" "$apks/core-test.apk"
  resign mesh mesh "$(debug mesh)"
  resign mesh mesh-test "$(tests mesh)"
  resign companion companion "$(debug companion)"
  resign offline offline "$(debug offline)"
  resign stranger stranger-mesh "$(debug mesh)"
  resign stranger stranger-core "$(debug core)"
else
  commit() { git -C "$set/$1" rev-parse HEAD; }
  here=$(dirname "$0")
  scenarios() { python3 "$here/knowledge_sync_e2e.py" --core-apk "$apks/core.apk" --core-test-apk "$apks/core-test.apk" \
    --mesh-apk "$apks/mesh.apk" --mesh-test-apk "$apks/mesh-test.apk" \
    --stranger-core-apk "$apks/stranger-core.apk" --stranger-mesh-apk "$apks/stranger-mesh.apk" \
    --companion-apk "$apks/companion.apk" --offline-apk "$apks/offline.apk" \
    --core-commit "$(commit core)" --mesh-commit "$(commit mesh)" --companion-commit "$(commit companion)" --offline-commit "$(commit offline)" \
    --out "${1:?report}"; }
  if scenarios "${4:?report}"; then exit 0; fi
  # Once, and only when an emulator itself broke down.
  "$here/device_gone.sh" 5554 5556 || exit 1
  "$here/device_report.sh"
  "$here/start_emulators.sh"
  rm -rf "$4"; scenarios "$4"
  printf '\nAn emulator stopped by itself in the first round; these are the results on two new ones.\n' >>"$4/summary.md"
fi
