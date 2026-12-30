#!/bin/bash
# Usage: tools/speed/run.sh [scale]. 1 is the full catalog (about three minutes), 0.02 a quick try.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; root="$(dirname "$(dirname "$here")")"
cd "$root"
rm -f app/build/test-results/testDebugUnitTest/TEST-nl.streamcore.SpeedBench.xml
gradle -q -I "$here/speed.init.gradle.kts" -Dbench.dir="$here" -Dbench.scale="${1:-1}" :app:testDebugUnitTest --tests '*SpeedBench'
sed -n 's/^.*BENCH|//p' app/build/test-results/testDebugUnitTest/TEST-nl.streamcore.SpeedBench.xml | awk -F'|' '{printf "%-46s %10s  %s\n",$1,$2,$3}'
