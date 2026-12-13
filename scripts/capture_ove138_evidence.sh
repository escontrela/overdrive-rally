#!/usr/bin/env bash
set -euo pipefail

# OVE-138: real-GL evidence for the decorative trees at 800x600 and 1280x720 (parked Stage 1
# scenes, reserved finish straight and a full-layout panorama from the production renderers).
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove138-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove138-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Ove138EvidenceCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
