#!/usr/bin/env bash
set -euo pipefail

# OVE-103: render a long scripted grass route through the production Stage 1 screen.
# Not a physical desktop smoke test: the route keeps the four wheels on grass and the
# stress phase intentionally exceeds the high-water mark to show repeated recycling.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

OUT="docs/evidence/ove-103"
mkdir -p "$OUT"
rm -f "$OUT"/normal-t*.png "$OUT"/stress-t*.png

mvn -q test-compile
mvn -q dependency:build-classpath -Dmdep.includeScope=test \
  -Dmdep.outputFile=target/ove103-evidence-classpath.txt

CLASSPATH="target/classes:target/test-classes:$(cat target/ove103-evidence-classpath.txt)"
JAVA_ARGS=(-cp "$CLASSPATH" com.davidpe.overdriverally.infrastructure.gdx.screen.GrassPoolCapture "$OUT")
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_ARGS=(-XstartOnFirstThread "${JAVA_ARGS[@]}")
fi

java "${JAVA_ARGS[@]}" | tee "$OUT/capture.log"
