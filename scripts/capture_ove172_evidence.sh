#!/usr/bin/env bash
set -euo pipefail

# OVE-172: real-GL evidence for Welcome GARAGE entry, both Workshop sidebar vehicles
# (mouse), the "To be confirmed" sheet and Stage 1 driving poses for Astra and Porsche,
# at 800x600/1280x720.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q -o test-compile
mvn -q -o dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove172-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove172-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Ove172EvidenceCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
