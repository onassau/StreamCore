#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
kotlinc app/src/main/java/nl/streamcore/Model.kt app/src/main/java/nl/streamcore/M3u.kt tools/CoreChecks.kt -include-runtime -d "$OUT/checks.jar"
java -jar "$OUT/checks.jar"
