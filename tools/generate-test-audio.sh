#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Regenerates the synthetic test tones bundled for stage-2 player testing.
# Output is original, generated material (no third-party audio).
set -euo pipefail
out="$(dirname "$0")/../app/src/main/assets/test-audio"
mkdir -p "$out"

# gen <name> <seconds> <f1> <f2> <f3> <pulse Hz>
gen() {
  local name=$1 dur=$2 f1=$3 f2=$4 f3=$5 p=$6
  ffmpeg -hide_banner -loglevel error -y -f lavfi \
    -i "aevalsrc=(0.22*sin(2*PI*${f1}*t)+0.16*sin(2*PI*${f2}*t)+0.14*sin(2*PI*${f3}*t))*(0.55+0.45*sin(2*PI*${p}*t))*min(1\,t/2)*min(1\,(${dur}-t)/2):s=48000:d=${dur}" \
    -ac 1 -c:a libopus -b:a 48k "$out/${name}.ogg"
}

gen uji-1 60  220.00 277.18 329.63 0.5   # A major, slow pulse
gen uji-2 90  196.00 246.94 293.66 1.0   # G major
gen uji-3 180 174.61 220.00 261.63 0.25  # F major, long (screen-off test)
ls -la "$out"
