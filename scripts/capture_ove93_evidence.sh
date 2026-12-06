#!/usr/bin/env bash
set -euo pipefail

# OVE-93: real-GL evidence for the empty grandstands and their solid collision response.
# Produces straight/curve captures at 800x600 and 1280x720 for the four camera zooms, real
# Stage 1 captures of the same scenes, and a collision log (frontal, oblique, corner, 200 km/h).
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove93-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove93-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Ove93EvidenceCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
