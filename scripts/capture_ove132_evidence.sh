#!/usr/bin/env bash
set -euo pipefail

# OVE-132: render the real Stage 1 screen (sand runoff + guard barrier) around the lap and a
# driven barrier contact at 800x600 / 1280x720. Evidence under docs/evidence/ove-132/.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove132-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove132-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Ove132EvidenceCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}" | tee docs/evidence/ove-132/capture.log
