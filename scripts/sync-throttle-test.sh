#!/usr/bin/env bash
# Phase 6 check without a phone: sends the teacher phone's real sync code (run on the JVM)
# through a 50 kbit/s, +300 ms proxy to a running server, then reads the dashboard.
#
#   make server                      # in another terminal (needs SYNC_TOKEN, see Makefile)
#   scripts/sync-throttle-test.sh    # SERVER=http://127.0.0.1:8080 KBPS=50 EVENTS=400 by default
set -euo pipefail
cd "$(dirname "$0")/.."

SERVER="${SERVER:-http://127.0.0.1:8080}"
KBPS="${KBPS:-50}"
EVENTS="${EVENTS:-400}"
PROXY_PORT="${PROXY_PORT:-8090}"
TOKEN="${SYNC_TOKEN:-$(sed -n 's/^syncToken=//p' android/demo-secrets.properties 2>/dev/null)}"
[ -n "$TOKEN" ] || { echo "No sync token: set SYNC_TOKEN or build the app once to create android/demo-secrets.properties" >&2; exit 1; }

curl -fsS "$SERVER/health" >/dev/null || { echo "Server not reachable at $SERVER (run: make server)" >&2; exit 1; }
target="${SERVER#http://}"; target="${target%%/*}"

python3 scripts/throttle_proxy.py --listen "$PROXY_PORT" --target "$target" --kbps "$KBPS" --latency-ms 300 &
proxy=$!
trap 'kill $proxy 2>/dev/null || true' EXIT
sleep 1

echo "Sending $EVENTS events through $KBPS kbit/s…"
start=$(date +%s)
(cd android && PRACTICEPAL_SYNC_URL="http://127.0.0.1:$PROXY_PORT" PRACTICEPAL_SYNC_TOKEN="$TOKEN" PRACTICEPAL_SYNC_EVENTS="$EVENTS" \
  ./gradlew -q :app:testDebugUnitTest --tests '*SyncClientTest.live*' --rerun-tasks -i 2>&1 | grep -E "live sync|sync attempt|FAILED" || true)
echo "Took $(( $(date +%s) - start )) s including Gradle start-up."

echo "Dashboard for the test class:"
curl -fsS "$SERVER/dashboard?classId=IX-LIVE" | python3 -c '
import json, sys
d = json.load(sys.stdin)
print("  last synced:", d["lastSyncedAt"], "| students:", d["students"], "| answers:", d["answers"])
for t in d["topics"]:
    name, pct = t["name"]["en"], t["mastery"] * 100
    print(f"  {name:<35} {pct:5.1f}%")
'
