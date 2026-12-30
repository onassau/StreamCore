#!/bin/bash
# Usage: tools/speed/run.sh [scale]. 1 is the full catalog (about three minutes), 0.02 a quick try.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; root="$(dirname "$(dirname "$here")")"
cd "$root"
gradle -q -I "$here/speed.init.gradle.kts" -Dbench.dir="$here" -Dbench.scale="${1:-1}" :app:testDebugUnitTest --tests '*SpeedBench' | grep -E '^ *BENCH\|' | sed 's/^ *BENCH|//' | column -t -s '|'
