#!/usr/bin/env bash
# OVE-148: real-GL evidence (Settings with EXTREMA_LEJANA, in-game PageUp/PageDown cycle ending
# at the farthest zoom with HUD/minimap, pit fork/merge seams) at 800x600 and 1280x720.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove148-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove148-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Ove148EvidenceCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
