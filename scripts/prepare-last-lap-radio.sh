#!/usr/bin/env bash
# Original, offline speech synthesis using FFmpeg's US English RMS voice (libflite).
# Bandpass and compression evoke pit radio without music, samples or an external service.
set -euo pipefail
cd "$(dirname "$0")/.."
out=src/main/resources/assets/audio/radio/last-lap-v1.wav
mkdir -p "$(dirname "$out")"
ffmpeg -hide_banner -loglevel error -y -f lavfi -i 'flite=text=Last lap.:voice=rms' \
  -af 'silenceremove=start_periods=1:start_duration=0.02:start_threshold=-48dB,highpass=f=250,lowpass=f=3200,acompressor=threshold=0.10:ratio=3:attack=4:release=65:makeup=3.1,alimiter=limit=0.85,apad=pad_dur=0.08' \
  -ac 1 -ar 22050 -c:a pcm_s16le "$out"
