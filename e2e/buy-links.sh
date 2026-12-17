#!/usr/bin/env bash
# E2E: a book's screen has a "Where to buy" section linking to Waterstones, Amazon UK and Daunt Books, and
# tapping each opens that shop's search for the book in the browser.
#
# Ways this can fail, each checked below:
#   1. The section is missing from the book screen.
#   2. A shop is missing, or another shop shows instead.
#   3. Tapping a shop does nothing (no browser intent is fired) or crashes the app.
#   4. A link goes to the wrong site (for example amazon.com instead of amazon.co.uk).
#   5. The title and author aren't in the link, or aren't encoded: an accent (Dèy) or a space breaks it.
#   6. A subtitle ("Stag Dance: A Quartet") is kept and narrows the shop's search to nothing.
#
# Chrome's own address bar can't be read on a fresh emulator (its first-run screen asks to accept terms), so
# the check reads two logs instead: the system's record that a browser was started for the shop's site, and
# the app's "BookAwards: opening <url>" line with the full link.
#
# Usage: e2e/buy-links.sh <device-serial>   (required: a phone may be connected as well as the emulator)
# Clears the app's data first. Leaves screenshots, layout dumps, the opened URLs and result.txt in
# e2e/artifacts/buy-links/<timestamp>/.
set -euo pipefail

cd "$(dirname "$0")/.."
[[ $# -ge 1 ]] || { echo "usage: $0 <device-serial>" >&2; exit 2; }
SERIAL=$1
ADB="${ANDROID_HOME:?set ANDROID_HOME}/platform-tools/adb"
adb() { "$ADB" -s "$SERIAL" "$@"; }

APP=com.theseuntaylor.bookawards
BOOK='Dèy'
OUT="e2e/artifacts/buy-links/$(date +%Y%m%d-%H%M%S)"
mkdir -p "$OUT"

fail() { echo "FAIL: $1" | tee "$OUT/result.txt"; exit 1; }
capture() { android screen capture --device "$SERIAL" -o "$OUT/$1.png" >/dev/null; layout_json >"$OUT/$1.json"; }

# The layout as JSON. A fresh emulator's first call prints an installation notice before it, and it can be
# empty while the app is still drawing, so retry a few times.
layout_json() {
    local out
    for _ in 1 2 3 4 5; do
        out=$(android layout --device "$SERIAL" | sed -n '/^\[/,$p')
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

wait_for() {
    for _ in $(seq 1 "$2"); do
        labels | grep -qE "$1" && return 0
        sleep 1
    done
    return 1
}

# Scrolls down until a label matching $1 is on screen, at most $2 screens.
scroll_to() {
    for _ in $(seq 1 "$2"); do
        labels | grep -qE "$1" && return 0
        # Slow enough not to fling: a fling can carry the list past the label between looks, or move it
        # after the look and before the tap.
        adb shell input swipe 540 1700 540 900 1000
        sleep 1
    done
    return 1
}

# The site of the last browser intent the system started since the log was cleared (it hides the path).
started_site() {
    adb logcat -d -s ActivityTaskManager:I | grep -o 'act=android.intent.action.VIEW dat=[^ ]*' | tail -1 | sed 's/.*dat=//; s/\.\.\.$//'
}

# The full link the app last opened, from its own log line.
opened_url() {
    adb logcat -d | grep -o 'BookAwards: opening .*' | tail -1 | sed 's/BookAwards: opening //'
}

# ANDROID_SERIAL keeps Gradle from installing on every connected device.
ANDROID_SERIAL="$SERIAL" ./gradlew :composeApp:installDebug -q
adb shell pm clear "$APP" >/dev/null
adb shell am start -W -n "$APP/.MainActivity" >/dev/null
wait_for '^20[0-9][0-9]$' 15 || fail "the list never showed a year"

scroll_to "^$BOOK$" 30 || fail "couldn't find $BOOK on Home"
tap "$BOOK" "couldn't tap $BOOK"
wait_for '^Nominations$' 10 || fail "$BOOK's screen didn't open"
capture 1-book

# 1. The section is on the book screen.
scroll_to '^Where to buy$' 6 || fail "the book screen has no Where to buy section"
adb shell input swipe 540 1500 540 1000 400
sleep 1
capture 2-where-to-buy

# Brings the app back in front of the browser. Relaunching usually does it; when Chrome keeps the front (a
# prompt of its own is open), Back closes the prompt and then the browser.
back_to_book() {
    adb shell am start -W -n "$APP/.MainActivity" >/dev/null
    wait_for '^Where to buy$' 5 && return 0
    for _ in 1 2 3; do
        adb shell input keyevent BACK
        wait_for '^Where to buy$' 3 && return 0
    done
    return 1
}

# 2-5. Each shop is there, and tapping it opens that shop's search for this book.
check_shop() {
    local shop=$1 expected=$2 step=$3 site url
    wait_for "^$shop$" 3 || fail "Where to buy has no $shop link"
    adb logcat -c
    tap "$shop" "couldn't tap $shop"
    sleep 3
    site=$(started_site)
    url=$(opened_url)
    echo "$shop | started $site | opened $url" >>"$OUT/opened-urls.txt"
    [[ -n "$site" ]] || fail "tapping $shop didn't start a browser"
    [[ "$expected" == "$site"* ]] || fail "tapping $shop started a browser at $site, expected $expected"
    [[ "$url" == "$expected"* ]] || fail "$shop opened '$url', expected it to start with $expected"
    capture "$step-$(tr '[:upper:] ' '[:lower:]-' <<<"$shop")"
    back_to_book || fail "coming back from $shop didn't return to the book screen"
}
# "Dèy Edwidge Danticat", percent-encoded as UTF-8.
QUERY='D%C3%A8y%20Edwidge%20Danticat'
check_shop 'Waterstones' "https://www.waterstones.com/books/search/term/$QUERY" 3
check_shop 'Amazon' "https://www.amazon.co.uk/s?i=stripbooks&k=$QUERY" 4
check_shop 'Daunt Books' "https://dauntbooks.co.uk/?s=$QUERY" 5

adb shell pidof "$APP" >/dev/null || fail "the app isn't running after the links were opened"

# 6. A subtitle is left out of the search.
adb shell am force-stop "$APP"
adb shell am start -W -n "$APP/.MainActivity" >/dev/null
wait_for '^20[0-9][0-9]$' 15 || fail "the list never showed a year after restarting"
scroll_to '^Stag Dance: A Quartet$' 30 || fail "couldn't find Stag Dance: A Quartet on Home"
tap 'Stag Dance: A Quartet' "couldn't tap Stag Dance: A Quartet"
wait_for '^Nominations$' 10 || fail "Stag Dance's screen didn't open"
scroll_to '^Where to buy$' 6 || fail "Stag Dance's screen has no Where to buy section"
adb shell input swipe 540 1500 540 1000 400
sleep 1
check_shop 'Daunt Books' "https://dauntbooks.co.uk/?s=Stag%20Dance%20Torrey%20Peters" 6

echo "PASS: Where to buy links to Waterstones, Amazon UK and Daunt Books with the book's encoded title and author" | tee "$OUT/result.txt"
