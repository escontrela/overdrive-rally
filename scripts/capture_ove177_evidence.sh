#!/usr/bin/env bash
set -euo pipefail

# OVE-177: real-GL evidence for the per-record car in the Hall of Fame — a byte-exact v1 legacy
# record upgraded on save beside new Porsche/Astra/Audi records, at 800x600 and 1280x720,
# plus a simulation log (OVE-177-EVIDENCE.log).
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q -o test-compile
mvn -q -o dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove177-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove177-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Ove177EvidenceCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
