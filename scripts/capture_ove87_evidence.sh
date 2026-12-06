#!/usr/bin/env bash
set -euo pipefail

# OVE-87: real-GL evidence for the widened 194-unit track and 150/100/50 m braking panels.
# Writes production-renderer overviews (straight, curve, chicane, U turn) at 800x600 and
# 1280x720 with the same camera zoom, plus real Stage 1 approach and pass captures at all four
# zoom levels. The camera is allowed to converge at driving speed before each in-game capture.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove87-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove87-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Ove87EvidenceCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
