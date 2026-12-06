#!/usr/bin/env bash
set -euo pipefail

# OVE-75: render the real Stage 1 screen + minimap into 800x600 and 1280x720 PNGs.
# Evidence is written under docs/evidence/ove-75/.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove75-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove75-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Stage1MinimapCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
