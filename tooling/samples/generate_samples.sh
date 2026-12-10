#!/usr/bin/env bash
# Generates the sample video store of samples/videos (NFR-03): six short synthetic clips made only from ffmpeg test
# sources, so the repository ships no third-party content. Each video is a .mp4 (VP9, no audio, like the E2E fixtures:
# every browser plays it, also Playwright's Chromium), a .webp thumbnail and a .json with the same fields as the output
# of tooling/videoGrabber. Docker mounts this folder when no store of your own is configured (see DEVELOPMENT.md).
#
# Usage, from the repo root: tooling/samples/generate_samples.sh [output folder, default samples/videos]
# Needs ffmpeg with libvpx-vp9 and libwebp. Running it again overwrites the files; the ids stay the same, so a backend
# that already imported them does not import them twice.
set -euo pipefail

OUT="${1:-samples/videos}"
SECONDS_PER_CLIP=10
SIZE=640x360
mkdir -p "$OUT"

# id | ffmpeg lavfi source | title | description | timestamp (publication date)
CLIPS=(
  "sample-colour-bars|smptehdbars=size=${SIZE}:rate=25,drawbox=x='mod(t*120,iw)':y=0:w=24:h=ih:color=white@0.6:t=fill|Colour Bars Test Pattern|Broadcast colour bars with a moving sweep. A sample video generated with ffmpeg, so the catalog is not empty on a clean machine.|1733011200"
  "sample-mandelbrot|mandelbrot=size=${SIZE}:rate=25:start_scale=3:end_scale=0.3|Mandelbrot Zoom|A slow zoom into the Mandelbrot set. #fractal #maths|1733270400"
  "sample-game-of-life|life=size=160x90:rate=25:ratio=0.3:death_color=#101820:life_color=#ff4d5a:mold=10:mold_color=#2ec4b6,scale=${SIZE}:flags=neighbor|Game of Life|Conway's Game of Life on a small board, cells fading as they die. #simulation|1733529600"
  "sample-rule-110|cellauto=size=160x90:rate=25:rule=110:random_fill_ratio=0.5,scale=${SIZE}:flags=neighbor,negate|Rule 110 Automaton|An elementary cellular automaton (rule 110) scrolling down the screen.|1733788800"
  "sample-gradients|gradients=size=${SIZE}:rate=25:speed=0.02:nb_colors=4|Colour Gradients|Four colours drifting into each other. Relaxing background loop. #ambient|1734048000"
  "sample-test-source|testsrc2=size=${SIZE}:rate=25|Moving Test Source|The classic ffmpeg test source: a counter, a moving gradient and colour patches.|1734307200"
)

for clip in "${CLIPS[@]}"; do
  IFS='|' read -r id source title description timestamp <<<"$clip"
  echo "Generating $id"
  ffmpeg -v error -y -f lavfi -i "$source" -t "$SECONDS_PER_CLIP" -an \
    -c:v libvpx-vp9 -crf 45 -b:v 150k -maxrate 200k -bufsize 400k \
    -deadline good -cpu-used 4 -row-mt 1 -pix_fmt yuv420p -movflags +faststart "$OUT/$id.mp4"
  ffmpeg -v error -y -ss 3 -i "$OUT/$id.mp4" -frames:v 1 -vf scale=320:180 -c:v libwebp -quality 75 "$OUT/$id.webp"
  cat >"$OUT/$id.json" <<EOF
{
  "id": "$id",
  "width": ${SIZE%x*},
  "height": ${SIZE#*x},
  "duration": $SECONDS_PER_CLIP,
  "title": "$title",
  "user": "ProTube Samples",
  "timestamp": $timestamp,
  "meta": {
    "description": "$description",
    "comments": [
      { "text": "Generated with ffmpeg, no copyright worries.", "author": "protube-team", "timestamp": $((timestamp + 3600)), "like_count": 1 }
    ]
  }
}
EOF
done

echo "Done: $(ls "$OUT" | wc -l) files in $OUT ($(du -sh "$OUT" | cut -f1))"
