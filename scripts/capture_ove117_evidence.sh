#!/usr/bin/env bash
set -euo pipefail

# OVE-117: real-GL evidence for Welcome + Hall of Fame at 800x600 and 1280x720.
# Uses isolated temporary repositories; production still registers exactly Monza.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove117-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove117-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Ove117EvidenceCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
