#!/usr/bin/env bash
set -euo pipefail

# OVE-171: real-GL evidence for the generic trainer notification card — a real autopilot lap
# through the Training coordinator, the session-worst text and an arbitrary message mid-typing
# and complete, at 800x600 and 1280x720, plus a simulation log (trainer-card.log).
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q -o test-compile
mvn -q -o dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove171-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove171-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Ove171EvidenceCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
