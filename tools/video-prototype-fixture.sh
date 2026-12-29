#!/bin/bash
# Builds a synthetic H.264/AAC clip with rotation metadata, a color bar and visible motion.
set -euo pipefail
destination=${1:?Indica dónde guardar el MP4}
duration=${2:-30}
ffmpeg_bin=${FFMPEG_BIN:-ffmpeg}
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
"$ffmpeg_bin" -hide_banner -loglevel error -y \
    -f lavfi -i "color=c=0x188F38:s=480x640:r=30:d=$duration" \
    -f lavfi -i "testsrc2=s=64x64:r=30:d=$duration" \
    -f lavfi -i "sine=frequency=440:sample_rate=48000:duration=$duration" \
    -filter_complex '[0:v]drawbox=x=0:y=0:w=iw:h=120:color=0xffdb26:t=fill[base];[base][1:v]overlay=120:200[v]' \
    -map '[v]' -map 2:a -c:v libx264 -pix_fmt yuv420p -g 30 -threads 4 -c:a aac "$work/input.mp4"
"$ffmpeg_bin" -hide_banner -loglevel error -y -display_rotation 90 -i "$work/input.mp4" -c copy "$destination"
