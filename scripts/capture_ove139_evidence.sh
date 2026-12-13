#!/usr/bin/env bash
set -euo pipefail

# OVE-139: real-GL evidence (sand dust birth/dissipation, near trees with the normal follow
# camera, pit entry/buildings/exit) at 800x600 and 1280x720 from the production screen.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove139-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove139-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Ove139EvidenceCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
