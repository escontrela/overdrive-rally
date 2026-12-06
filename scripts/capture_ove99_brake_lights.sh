#!/usr/bin/env bash
set -euo pipefail

# OVE-99/102: render the production Stage 1 screen with real GameInput brake/handbrake keys and
# write comparative ON/OFF captures for the three poses, near/far zoom, headings and movement.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove99-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove99-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Stage1BrakeLightsCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
