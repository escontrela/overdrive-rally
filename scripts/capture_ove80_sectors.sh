#!/usr/bin/env bash
set -euo pipefail

# OVE-80: drive the real session with the deterministic evidence autopilot, then render
# the production Stage 1 HUD (S1/S2/S3, lap rows and minimap) to 800x600 and 1280x720 PNGs.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove80-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove80-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.Stage1SectorHudCapture)
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}"
