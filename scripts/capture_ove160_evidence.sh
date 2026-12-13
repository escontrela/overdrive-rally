#!/usr/bin/env bash
set -euo pipefail

# OVE-160–OVE-164: real-GL evidence (twin control towers abreast at 800x600 and 1280x720 with
# the normal MEDIA camera, north tower at all five camera distances) from the production screen.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove160-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove160-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Ove160EvidenceCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
