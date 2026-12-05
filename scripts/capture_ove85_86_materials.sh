#!/usr/bin/env bash
set -euo pipefail

# OVE-85/OVE-86: render the real Stage 1 terrain with the fine grass/asphalt materials.
# It also logs the real GL version, texture dimensions, Repeat/Linear setup and glGetError.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

OUT="docs/evidence/ove-85-86"
mkdir -p "$OUT"

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove8586-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove8586-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.visual.TrackEdgeCapture "$OUT")
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}" | tee "$OUT/capture.log"
