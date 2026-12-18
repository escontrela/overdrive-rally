#!/usr/bin/env bash
set -euo pipefail

# OVE-165: real-GL evidence for the S08 centerline cone row — approach, whole row ending
# before the 150 m board, clean passes in both lanes, centre hit and reset, at 800x600
# and 1280x720, plus a simulation log (cones.log).
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q -o test-compile
mvn -q -o dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove165-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove165-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Ove165EvidenceCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
