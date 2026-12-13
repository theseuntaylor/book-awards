#!/usr/bin/env bash
# Maestro E2E (iOS): opens every running show in data/shows.json and checks its page fits the screen
# (flow: e2e/maestro/ios-every-show.yaml).
# Usage: e2e/maestro-ios-every-show.sh [simulator-udid]   (defaults to the booted iPhone simulator)
# Builds the Debug app with the theatreEnabled flag on, serves data/shows.json locally (passed to the app as
# -showsDataUrl), and runs the flow on that simulator. Takes about 45 minutes.
# Leaves a screenshot of every show page, Maestro's logs, a JUnit report, the request log and result.txt in
# e2e/artifacts/maestro-ios-every-show/<timestamp>/.
set -euo pipefail

cd "$(dirname "$0")/.."
MAESTRO="$(command -v maestro || echo "$HOME/.maestro/bin/maestro")"
[[ -x "$MAESTRO" ]] || { echo "Maestro isn't installed: curl -fsSL https://get.maestro.mobile.dev | bash"; exit 1; }

OUT="e2e/artifacts/maestro-ios-every-show/$(date +%Y%m%d-%H%M%S)"
mkdir -p "$OUT"
udid="${1:-$(xcrun simctl list devices booted | grep -E '^\s+iPhone' | head -1 | grep -oE '[0-9A-F-]{36}' || true)}"
[[ -n "$udid" ]] || { echo "FAIL: no booted iPhone simulator; boot one or pass its UDID" | tee "$OUT/result.txt"; exit 1; }

# Build and install the Debug app with the Theatre tab on.
(cd iosApp && xcodegen generate --quiet)
xcodebuild build \
    ORG_GRADLE_PROJECT_theatreEnabled=true \
    -project iosApp/iosApp.xcodeproj \
    -scheme iosAppE2E \
    -destination "platform=iOS Simulator,id=$udid" \
    -derivedDataPath "$OUT/build" >"$OUT/xcodebuild.log" 2>&1 \
    || { echo "FAIL: the build failed; see $OUT/xcodebuild.log" | tee "$OUT/result.txt"; exit 1; }
xcrun simctl install "$udid" "$OUT/build/Build/Products/Debug-iphonesimulator/BookAwards.app"

# The running shows in the order the Theatre list shows them (ShowQueries.theatreSections), as Maestro
# text patterns: the picks first, then On now (closing soonest first), Opening soon and Later (opening soonest).
shows=$(python3 - <<'PY'
import datetime, json, re
data = json.load(open("data/shows.json"))
shows = data["shows"] if isinstance(data, dict) else data
today = datetime.date.today()
soon = (today + datetime.timedelta(days=30)).isoformat()
today = today.isoformat()
running = [s for s in shows if not s.get("endDate") or s["endDate"] >= today]

def section(s):
    start = s.get("startDate")
    return 0 if not start or start <= today else 1 if start <= soon else 2

def ordered(group):
    out = []
    for n in range(3):
        part = [s for s in group if section(s) == n]
        if n == 0:
            part.sort(key=lambda s: (s.get("endDate") is None, s.get("endDate") or "", s["title"]))
        else:
            part.sort(key=lambda s: (s["startDate"], s["title"]))
        out += part
    return out

picks = [s for s in running if s.get("likelyToWatch")]
others = [s for s in running if not s.get("likelyToWatch")]
print(json.dumps([{"title": re.escape(s["title"]), "name": s["title"]} for s in ordered(picks) + ordered(others)]))
PY
)
count=$(python3 -c 'import json, sys; print(len(json.loads(sys.argv[1])))' "$shows")

PORT=8768
touch "$OUT/requests.log"
python3 e2e/serve_awards.py "$PORT" data/shows.json "$OUT/requests.log" /shows.json & server_pid=$!
trap 'kill "$server_pid" 2>/dev/null || true' EXIT
sleep 1

status=0
"$MAESTRO" --device "$udid" test e2e/maestro/ios-every-show.yaml \
    -e SHOWS_DATA_URL="http://127.0.0.1:$PORT/shows.json" -e SHOWS="$shows" \
    --format junit --output "$OUT/report.xml" \
    --test-output-dir "$OUT/maestro" >"$OUT/maestro.log" 2>&1 || status=$?

mkdir -p "$OUT/screenshots"
find "$OUT/maestro" -name 'show-*.png' -exec mv {} "$OUT/screenshots/" \; 2>/dev/null || true
shots=$(find "$OUT/screenshots" -name 'show-*.png' | wc -l | tr -d ' ')

if ! grep -q "^/shows.json status=200" "$OUT/requests.log"; then
    echo "FAIL: the app never fetched the served shows; see $OUT/requests.log" | tee "$OUT/result.txt"
    exit 1
fi
if [[ $status -ne 0 ]]; then
    echo "FAIL after $shots of $count shows: $(grep -m1 '\[Failed\]' "$OUT/maestro.log" | sed 's/.*) (//; s/)$//')" | tee "$OUT/result.txt"
    echo "See $OUT/maestro.log and $OUT/screenshots/" | tee -a "$OUT/result.txt"
    exit 1
fi
echo "PASS: all $count running shows open, load their image, and fit the status menu and Book tickets on screen ($shots screenshots)" | tee "$OUT/result.txt"
