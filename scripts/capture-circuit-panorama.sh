#!/usr/bin/env bash
# Generate a whole-circuit north-up PNG. Monza is today's CLI default.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUTPUT="${1:-$ROOT/monza-panorama.png}"
WIDTH="${2:-6400}"
MODE="${3:-FREE_TRAINING}"
TIME_OF_DAY="${4:-DAY}"
CIRCUIT="${5:-monza}"
# Resolve relative output before switching to the repo so callers can choose their own directory.
case "$OUTPUT" in /*) ;; *) OUTPUT="$PWD/$OUTPUT" ;; esac
cd "$ROOT"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
MVN=(mvn)
if [[ -n "${MAVEN_SETTINGS:-}" ]]; then MVN+=(-s "$MAVEN_SETTINGS"); fi
if [[ -n "${MAVEN_REPO_LOCAL:-}" ]]; then MVN+=("-Dmaven.repo.local=$MAVEN_REPO_LOCAL"); fi
"${MVN[@]}" -q test-compile dependency:build-classpath "-Dmdep.outputFile=$WORK/classpath"
CP="target/classes:target/test-classes:$(cat "$WORK/classpath")"
if [[ "${HEADLESS:-0}" == 1 || ( "$(uname)" == Linux && -z "${DISPLAY:-}" && -z "${WAYLAND_DISPLAY:-}" ) ]]; then
  # The off-screen harness shares the same CircuitPanoramaCapture as the desktop launcher.
  "${MVN[@]}" -q dependency:copy -Dartifact=org.lwjgl:lwjgl-egl:3.3.3 "-DoutputDirectory=$WORK"
  CP="$CP:$WORK/lwjgl-egl-3.3.3.jar"
  javac -cp "$CP" -d "$WORK" scripts/HeadlessCircuitPanorama.java
  EGL_PLATFORM="${EGL_PLATFORM:-surfaceless}" java -cp "$WORK:$CP" com.badlogic.gdx.backends.lwjgl3.HeadlessCircuitPanorama "$OUTPUT" "$WIDTH" "$MODE" "$TIME_OF_DAY" "$CIRCUIT"
else
  JAVA=(java)
  if [[ "$(uname)" == Darwin ]]; then JAVA+=(-XstartOnFirstThread); fi
  "${JAVA[@]}" -cp "$CP" com.davidpe.overdriverally.visual.CircuitPanoramaCapture "$OUTPUT" "$WIDTH" "$MODE" "$TIME_OF_DAY" "$CIRCUIT"
fi
printf 'Panorama saved: %s\n' "$OUTPUT"
