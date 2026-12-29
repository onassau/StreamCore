#!/usr/bin/env bash
# The APKs of the release set, as people will get them: <set>/<app> built as an optimized release, or the
# published file when the app is not going to change. Usage: build.sh <checkouts> <set.json> <output folder>
set -euo pipefail
root=${1:?checkouts}; answer=${2:?answer of resolve.py}; out=${3:?output folder}
tools="${ANDROID_HOME:?ANDROID_HOME required}/build-tools/35.0.0"
field() { python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["apps"][sys.argv[2]][sys.argv[3]] or "")' "$answer" "$1" "$2"; }
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT; mkdir -p "$out"

# Every app gets one certificate of its own, for the published and the new version alike, so that Android
# accepts the update. The keys live as long as this script. The real key never leaves the signing job.
export KEY_PASSWORD; KEY_PASSWORD=$(openssl rand -hex 16)
sign() {
  "$tools/zipalign" -f -P 16 4 "$2" "$work/aligned.apk"
  "$tools/apksigner" sign --ks "$work/$1.p12" --ks-type PKCS12 --ks-key-alias gate --ks-pass env:KEY_PASSWORD --out "$3" "$work/aligned.apk"
}
published() { # app tag: the file of the release, with its own checksum and certificate
  local repository folder="$work/$1"; repository=$(field "$1" repository); mkdir -p "$folder"
  for file in "$repository-$2.apk" SHA256SUMS certificate-sha256.txt; do
    curl -sSfL --retry 4 -o "$folder/$file" "https://github.com/onassau/$repository/releases/download/$2/$file"
  done
  (cd "$folder" && sha256sum -c SHA256SUMS >&2)
  "$tools/apksigner" verify --print-certs "$folder/$repository-$2.apk" | grep -qi "certificate SHA-256 digest: $(tr -d '[:space:]' < "$folder/certificate-sha256.txt")"
  printf '%s\n' "$folder/$repository-$2.apk"
}
for app in core companion mesh offline; do
  keytool -genkeypair -keystore "$work/$app.p12" -storetype PKCS12 -alias gate -keyalg RSA -keysize 2048 -validity 2 \
    -dname "CN=Throwaway $app" -storepass:env KEY_PASSWORD 2>/dev/null
  tag=$(field "$app" published)
  if [[ "$(field "$app" kind)" == published ]]; then
    apk=$(published "$app" "$tag")
  else
    if [[ -n "$tag" ]]; then old=$(published "$app" "$tag"); sign "$app" "$old" "$out/$app-published.apk"; fi
    # Only a rate-limited dependency download is retried; every other failure stops at once.
    for attempt in 1 2 3 4; do
      if gradle -p "$root/$app" :app:assembleRelease 2>&1 | tee "$work/build.log"; then break; fi
      test "$attempt" -lt 4; grep -q 'status code 429' "$work/build.log"; sleep $((attempt * 60))
    done
    apk="$root/$app/app/build/outputs/apk/release/app-release-unsigned.apk"
  fi
  badging=$("$tools/aapt" dump badging "$apk")
  [[ "$badging" == "package: name='$(field "$app" package)' versionCode='$(field "$app" build)' versionName='$(field "$app" version)'"* ]]
  [[ "$badging" != *application-debuggable* ]]
  sign "$app" "$apk" "$out/$app.apk"
done
gradle --stop >/dev/null
ls -l "$out"
