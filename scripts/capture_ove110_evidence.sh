#!/usr/bin/env bash
set -euo pipefail

# OVE-110: real-GL evidence for the ambient bird, its four wing poses, projected ground shadow
# and deterministic schedule at 800x600 and 1280x720.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove110-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove110-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Ove110EvidenceCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
