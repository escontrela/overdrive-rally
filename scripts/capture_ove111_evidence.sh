#!/usr/bin/env bash
set -euo pipefail

# OVE-111/115: real-GL evidence of a frontal grandstand collision, reverse selection with white
# lamps, a reverse turn, handbrake red priority and the return to forward at 800x600 and 1280x720.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove111-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove111-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Ove111EvidenceCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
