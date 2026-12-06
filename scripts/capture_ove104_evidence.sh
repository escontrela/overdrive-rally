#!/usr/bin/env bash
set -euo pipefail

# OVE-104: real-GL evidence for initial cone groups, first-impact flight and second-hit rolling.
# Produces world and Stage 1 captures at 800x600 and 1280x720 plus a deterministic physics log.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove104-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove104-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Ove104EvidenceCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
