#!/usr/bin/env bash
# Original silent synthetic test video. No third-party media or music is downloaded.
set -euo pipefail
out=nimivue-playback/src/androidTest/assets/generated
mkdir -p "$out"
ffmpeg -hide_banner -loglevel error -y -f lavfi -i 'testsrc2=size=128x72:rate=15' -t 4 -an -c:v libx264 -preset ultrafast -pix_fmt yuv420p -g 15 -movflags +faststart "$out/fixture.mp4"
ffmpeg -hide_banner -loglevel error -y -i "$out/fixture.mp4" -an -c:v copy -hls_time 1 -hls_list_size 0 -hls_segment_filename "$out/segment%d.ts" "$out/fixture.m3u8"
ffmpeg -hide_banner -loglevel error -y -i "$out/fixture.mp4" -an -c:v copy -seg_duration 1 -use_template 1 -use_timeline 1 -f dash "$out/fixture.mpd"
ffmpeg -hide_banner -loglevel error -y -f lavfi -i 'anullsrc=r=44100:cl=mono' -t 4 -c:a aac "$out/audio.m4a"
printf 'WEBVTT\n\n00:00:00.000 --> 00:00:04.000\nNimiFusion test subtitle\n' > "$out/sub.vtt"
