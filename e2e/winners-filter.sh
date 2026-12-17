#!/usr/bin/env bash
# E2E: the "Winners" filter chip hides every book that didn't win, on Home and in the Library, and
# switching it off brings them back.
# Usage: e2e/winners-filter.sh [device-serial]   (defaults to the only connected device)
# Clears the app's data first. Leaves screenshots, layout dumps and result.txt in
# e2e/artifacts/winners-filter/<timestamp>/.
set -euo pipefail

cd "$(dirname "$0")/.."
ADB="${ANDROID_HOME:?set ANDROID_HOME}/platform-tools/adb"
SERIAL_ARGS=()
[[ $# -ge 1 ]] && SERIAL_ARGS=(-s "$1")
adb() { "$ADB" "${SERIAL_ARGS[@]}" "$@"; }

APP=com.theseuntaylor.bookawards
OUT="e2e/artifacts/winners-filter/$(date +%Y%m%d-%H%M%S)"
mkdir -p "$OUT"

NOT_WINNERS='^(Shortlist|Longlist|Finalist|Nominee)$'

fail() { echo "FAIL: $1" | tee "$OUT/result.txt"; exit 1; }
capture() { android screen capture -o "$OUT/$1.png" >/dev/null; layout_json >"$OUT/$1.json"; }

# The layout as JSON. A fresh emulator's first call prints an installation notice before it, and it can be
# empty while the app is still drawing, so retry a few times.
layout_json() {
    local out
    for _ in 1 2 3 4 5; do
        out=$(android layout | sed -n '/^\[/,$p')
        [[ -n "$out" ]] && { printf '%s' "$out"; return 0; }
        sleep 1
    done
    return 1
}

# Every text and content description in the app window, one per line.
labels() {
    layout_json | python3 -c '
import json, sys
def walk(node):
    for key in ("text", "content-desc"):
        if node.get(key):
            yield node[key]
    for child in node.get("content", []) + node.get("children", []):
        yield from walk(child)
for window in json.load(sys.stdin):
    if window.get("package") == "'"$APP"'":
        for label in walk(window):
            print(label)'
}

# Prints "x y" for the first element whose text or content description is exactly $1.
center_of() {
    layout_json | python3 -c '
import json, sys
def walk(node):
    if node.get("text") == sys.argv[1] or node.get("content-desc") == sys.argv[1]:
        yield node["center"]
    for child in node.get("content", []) + node.get("children", []):
        yield from walk(child)
for window in json.load(sys.stdin):
    if window.get("package") == "'"$APP"'":
        for center in walk(window):
            print(center.strip("[]").replace(",", " "))
            raise SystemExit' "$1"
}

tap() {
    local xy
    xy=$(center_of "$1")
    [[ -n "$xy" ]] || fail "$2"
    # shellcheck disable=SC2086
    adb shell input tap $xy
}

# Waits up to $2 seconds for no label on screen to match the regex $1.
wait_until_gone() {
    for _ in $(seq 1 "$2"); do
        labels | grep -qE "$1" || return 0
        sleep 1
    done
    return 1
}

wait_for() {
    for _ in $(seq 1 "$2"); do
        labels | grep -qE "$1" && return 0
        sleep 1
    done
    return 1
}

# Scrolls the current list down until the label matching $1 appears (at most $2 screens), printing every
# label seen on the way.
scroll_through() {
    local stop=$1 seen
    for _ in $(seq 1 "${2:-25}"); do
        seen=$(labels)
        echo "$seen"
        grep -q "$stop" <<<"$seen" && return 0
        adb shell input swipe 540 1800 540 600 400
    done
}

./gradlew :composeApp:installDebug -q
adb shell pm clear "$APP" >/dev/null
adb shell am start -W -n "$APP/.MainActivity" >/dev/null

wait_for '^20[0-9][0-9]$' 15 || fail "the list never showed a year"
wait_for '^Winners' 3 || fail "there is no Winners chip"
capture 1-home

# 1. Without the filter, Home has books that didn't win (otherwise this check proves nothing).
before=$(scroll_through '^Earlier years are in the Library$')
grep -qE "$NOT_WINNERS" <<<"$before" || fail "Home shows no non-winners before filtering, so the check can't tell anything"

# 2. With it, Home lists winners only, all the way down.
tap 'Winners' "no Winners chip to tap"
wait_until_gone "$NOT_WINNERS" 5 || fail "tapping Winners didn't hide the non-winners on Home"
for _ in 1 2 3 4; do adb shell input swipe 540 600 540 1800 100; done
capture 2-home-winners
after=$(scroll_through '^Earlier years are in the Library$')
grep -qE "$NOT_WINNERS" <<<"$after" && fail "Home still shows a non-winner with Winners on: $(grep -E "$NOT_WINNERS" <<<"$after" | sort -u | tr '\n' ' ')"
grep -q '^Winner$' <<<"$after" || fail "Home shows no winners with Winners on"
capture 3-home-winners-end

# 3. The filter carries over to the Library.
tap 'Library' "no Library tab to tap"
wait_for '^Winner$' 10 || fail "the Library shows no winners with Winners on"
sleep 2
capture 4-library-winners
library=$(scroll_through '^never$' 8 | sort -u)
grep -qE "$NOT_WINNERS" <<<"$library" && fail "the Library shows a non-winner with Winners on"
grep -q '^Winner$' <<<"$library" || fail "the Library shows no winners with Winners on"

# 4. Switching it off brings the others back.
tap 'Winners' "no Winners chip to switch off"
wait_for "$NOT_WINNERS" 5 || fail "non-winners didn't come back after clearing Winners"
capture 5-library-all

echo "PASS: Winners hides every non-winner on Home and in the Library, and clearing it brings them back" | tee "$OUT/result.txt"
