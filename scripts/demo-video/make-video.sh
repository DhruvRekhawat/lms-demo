#!/usr/bin/env bash
# Renders the narrated demo video: app screens from DemoFramesTest, a real sync through a
# 50 kbit/s throttle, dashboard screenshots, Piper narration and ffmpeg assembly.
#
# Needs: the API on :8080 (make server) and the web dev server on :5173 (make web), psql,
# ffmpeg, Python 3 with Pillow, Node with Playwright, and a Piper voice:
#   PIPER=/path/to/piper VOICE=/path/to/en_US-lessac-medium.onnx \
#   DATABASE_URL=postgres://... scripts/demo-video/make-video.sh [workdir]
#
# WARNING: it empties the events tables of DATABASE_URL so the dashboard starts blank.
# Point it at a development database only.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
WORK="${1:-$ROOT/build/demo-video}"
: "${PIPER:?set PIPER to the piper binary}" "${VOICE:?set VOICE to a Piper .onnx voice}" "${DATABASE_URL:?set DATABASE_URL (dev database)}"
TOKEN="${SYNC_TOKEN:-$(sed -n 's/^syncToken=//p' "$ROOT/android/demo-secrets.properties")}"
[ -n "$TOKEN" ] || { echo "No sync token: build the app once (make apk-debug)." >&2; exit 1; }
curl -fsS http://127.0.0.1:8080/health >/dev/null || { echo "Start the API first (make server)." >&2; exit 1; }
curl -fsS http://127.0.0.1:5173/ >/dev/null || { echo "Start the web dev server first (make web)." >&2; exit 1; }

mkdir -p "$WORK"; rm -rf "$WORK/frames"
psql -q "$DATABASE_URL" -c "TRUNCATE events, sync_batches CASCADE"
node "$ROOT/scripts/demo-video/dashboard-shot.cjs" "$WORK/before.png" en >/dev/null

python3 "$ROOT/scripts/throttle_proxy.py" --listen 8090 --target 127.0.0.1:8080 --kbps 50 --latency-ms 300 &
PROXY=$!; trap 'kill $PROXY 2>/dev/null' EXIT; sleep 1

(cd "$ROOT/android" && PRACTICEPAL_DEMO_FRAMES="$WORK/frames" PRACTICEPAL_SYNC_URL=http://127.0.0.1:8090 \
  PRACTICEPAL_SYNC_TOKEN="$TOKEN" ./gradlew -q :app:recordRoborazziDebug --tests '*DemoFramesTest*' --rerun-tasks)
grep -q '"syncOk": true' "$WORK/frames/scenario.json" || { echo "The sync did not finish; see $WORK/frames/scenario.json" >&2; exit 1; }

sleep 2 # one dashboard poll
node "$ROOT/scripts/demo-video/dashboard-shot.cjs" "$WORK/after-en.png" en 1 >/dev/null
node "$ROOT/scripts/demo-video/dashboard-shot.cjs" "$WORK/after-bn.png" bn 1 >/dev/null

python3 "$ROOT/scripts/demo-video/compose.py" --frames "$WORK/frames" --dash "$WORK" --piper "$PIPER" --voice "$VOICE" \
  --work "$WORK/work" --out "$WORK/practice-pal-demo.mp4"
echo "Video: $WORK/practice-pal-demo.mp4"
