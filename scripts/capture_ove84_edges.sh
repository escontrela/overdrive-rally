#!/usr/bin/env bash
set -euo pipefail

# OVE-84: render the real Stage 1 terrain on a straight and on a curve at 800x600 / 1280x720.
# Evidence is written under docs/evidence/ove-84/.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove84-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove84-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.TrackEdgeCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
