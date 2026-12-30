#!/bin/bash
# Usage: tools/speed/run.sh [scale]. 1 is the full catalog (about three minutes), 0.02 a quick try.
# Or: tools/speed/run.sh known, for everything that looks at all stored descriptions (about two minutes).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; root="$(dirname "$(dirname "$here")")"
cd "$root"
test=SpeedBench; scale="${1:-1}"; if [ "$scale" = known ]; then test=KnownBench; scale=1; fi
rm -f app/build/test-results/testDebugUnitTest/TEST-nl.streamcore.$test.xml
gradle -q -I "$here/speed.init.gradle.kts" -Dbench.dir="$here" -Dbench.scale="$scale" :app:testDebugUnitTest --tests "*$test"
sed -n 's/^.*BENCH|//p' app/build/test-results/testDebugUnitTest/TEST-nl.streamcore.$test.xml | awk -F'|' '{printf "%-46s %10s  %s\n",$1,$2,$3}'
