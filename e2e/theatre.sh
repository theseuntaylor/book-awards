#!/usr/bin/env bash
# E2E: the launch's new-shows message waits for the Theatre tab, which lists the picks first and the rest by section, hides finished runs, tags the curated picks "Likely to watch"
# and filters to them, filters by venue (West End listings grouped), says when filters hide everything and clears them, saves a status, schedules reminders for
# it, and opens the venue's page to book. Then, rebuilt with the theatreEnabled flag off, there is no tab, no
# request for shows, and the reminders scheduled while it was on are gone.
# Usage: e2e/theatre.sh [device-serial]   (defaults to the only connected device)
# Serves dated test shows from a local server through `adb reverse`, and clears the app's data first.
# Installs on that device only. Leaves screenshots, UI dumps, the served file, the request log, the
# scheduled-job dump and result.txt in e2e/artifacts/theatre/<timestamp>/.
# Reinstalls the normal build and clears the test data when it finishes.
set -euo pipefail

cd "$(dirname "$0")/.."
ADB="${ANDROID_HOME:?set ANDROID_HOME}/platform-tools/adb"
if [[ $# -ge 1 ]]; then export ANDROID_SERIAL="$1"; fi
# Gradle's installDebug honours ANDROID_SERIAL, so other connected devices are left alone.
adb() { "$ADB" "$@"; }

APP=com.theseuntaylor.bookawards
PORT=8766
OUT="e2e/artifacts/theatre/$(date +%Y%m%d-%H%M%S)"
SERVED="$OUT/served-shows.json"
REQUESTS="$OUT/requests.log"
mkdir -p "$OUT"
touch "$REQUESTS"

server_pid=""
cleanup() {
    if [[ -n "$server_pid" ]]; then kill "$server_pid" 2>/dev/null || true; wait "$server_pid" 2>/dev/null || true; fi
    adb reverse --remove "tcp:$PORT" >/dev/null 2>&1 || true
    ./gradlew :composeApp:installDebug -q >/dev/null 2>&1 || echo "warning: couldn't reinstall the normal build"
    adb shell pm clear "$APP" >/dev/null 2>&1 || true
}
trap cleanup EXIT

# uiautomator sometimes answers "null root node" while the accessibility connection resets; that's retried.
dump_ui() {
    for _ in 1 2 3; do
        adb shell uiautomator dump /sdcard/e2e-ui.xml 2>&1 | grep -q "null root node" || { adb shell cat /sdcard/e2e-ui.xml; return; }
        sleep 1
    done
    fail "uiautomator couldn't read the screen three times in a row"
}
fail() { echo "FAIL: $1" | tee "$OUT/result.txt"; exit 1; }
capture() { adb exec-out screencap -p >"$OUT/$1.png"; dump_ui >"$OUT/$1.xml"; }
wait_for() {
    for _ in $(seq 1 "$2"); do
        dump_ui | grep -qE "$1" && return 0
        sleep 1
    done
    return 1
}
# Centre of the first node whose attributes match the regex $1, from the UI dump in $2.
center_in() {
    local bounds
    bounds=$(grep -oE "<node [^>]*$1[^>]*>" "$2" | head -1 | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tr '\n' ' ')
    [[ -n "$bounds" ]] || return 1
    read -r x1 y1 x2 y2 <<<"$bounds"
    echo "$(((x1 + x2) / 2)) $(((y1 + y2) / 2))"
}
top_of() { center_in "$1" "$2" | awk '{ print $2 }'; }
# Filter chips and list rows can carry the same text; the chip is the one highest on screen.
# Centre of the topmost node matching the regex $1 in the UI dump $2.
topmost_in() {
    grep -oE "<node [^>]*$1[^>]*>" "$2" | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | tr -c '0-9\n' ' ' |
        awk '{ print int(($1 + $3) / 2), int(($2 + $4) / 2) }' | sort -n -k2 | head -1
}
tap_topmost() {
    local file="$OUT/tap.xml"
    dump_ui >"$file"
    local point
    point=$(topmost_in "$1" "$file")
    [[ -n "$point" ]] || fail "nothing on screen matches $1"
    read -r x y <<<"$point"
    adb shell input tap "$x" "$y"
}
tap() {
    local file="$OUT/tap.xml"
    dump_ui >"$file"
    local point
    point=$(center_in "$1" "$file") || fail "nothing on screen matches $1"
    read -r x y <<<"$point"
    adb shell input tap "$x" "$y"
}

python3 e2e/test_shows.py >"$SERVED"

python3 e2e/serve_awards.py "$PORT" "$SERVED" "$REQUESTS" /shows.json & server_pid=$!
sleep 1
# The flag is off by default; both builds set it, so a local override can't change what is checked.
./gradlew :composeApp:installDebug -q -PtheatreEnabled=true -PshowsDataUrl="http://localhost:$PORT/shows.json"
adb reverse "tcp:$PORT" "tcp:$PORT" >/dev/null
adb shell pm clear "$APP" >/dev/null
# Granted up front so the bell doesn't stop at the system permission dialog.
adb shell pm grant "$APP" android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb shell am start -W -n "$APP/.MainActivity" >/dev/null

wait_for 'text="Theatre"' 15 || fail "the Theatre tab never appeared"
# The launch check finds the served shows new, but its message waits for the Theatre tab instead of covering Home.
for _ in $(seq 1 10); do [[ -s "$REQUESTS" ]] && break; sleep 1; done
sleep 3
capture 0-home-after-launch
grep -qE 'text="[0-9]+ new shows?"' "$OUT/0-home-after-launch.xml" && fail "the new shows message appeared on Home"
tap 'text="Theatre"'
wait_for 'text="[0-9]+ new shows?"' 8 || { capture 0-no-shows-message; fail "the new shows message didn't appear on the Theatre tab"; }
wait_for 'text="E2E On Now"' 15 || { capture 0-no-test-data; fail "the served test shows never appeared (see requests.log)"; }
capture 1-sections
grep -q 'text="E2E Ended"' "$OUT/1-sections.xml" && fail "a show that ended yesterday is still listed"
# The picks come first, in their own section, and not again under their dates.
order=('text="E2E On Now"' 'text="E2E Later"' 'text="Opening soon"' 'text="E2E Opening Soon"' 'text="E2E West End"')
previous=0
for item in "${order[@]}"; do
    y=$(top_of "$item" "$OUT/1-sections.xml") || fail "$item isn't on screen"
    (( y > previous )) || fail "$item is out of order"
    previous=$y
done

for title in "E2E On Now" "E2E Later"; do
    (( $(grep -o "text=\"$title\"" "$OUT/1-sections.xml" | wc -l) == 1 )) || fail "$title is listed more than once"
done

# Every show is listed; the picks carry the tag (the filter chip and the section header have the same text).
tags=$(grep -o 'text="Likely to watch"' "$OUT/1-sections.xml" | wc -l | tr -d ' ')
(( tags == 4 )) || fail "expected the Likely to watch filter, section and two tags, found $tags"

tap_topmost 'text="Likely to watch"'
sleep 1
capture 2-likely-to-watch
grep -q 'text="E2E On Now"' "$OUT/2-likely-to-watch.xml" || fail "the Likely to watch filter hid a picked show"
grep -q 'text="E2E Later"' "$OUT/2-likely-to-watch.xml" || fail "the Likely to watch filter hid a picked show"
grep -q 'text="On now"' "$OUT/2-likely-to-watch.xml" || fail "the filtered picks aren't grouped by date"
grep -q 'text="E2E Opening Soon"' "$OUT/2-likely-to-watch.xml" && fail "the Likely to watch filter left an untagged show"
grep -q 'text="E2E West End"' "$OUT/2-likely-to-watch.xml" && fail "the Likely to watch filter left an untagged show"
tap_topmost 'text="Likely to watch"'
wait_for 'text="E2E Opening Soon"' 5 || fail "turning the Likely to watch filter off didn't bring every show back"

# West End listings sit under one chip, not their own venue (whose name then only appears on the show's row).
dump_ui >"$OUT/venues.xml"
read -r _ chip_y <<<"$(topmost_in 'text="Likely to watch"' "$OUT/venues.xml")"
adb shell input swipe 900 "$chip_y" 100 "$chip_y" 300
sleep 1
capture 3-venue-chips
grep -q 'text="West End &amp; other"' "$OUT/3-venue-chips.xml" || fail "no West End & other venue chip"
(( $(grep -o 'text="E2E West End House"' "$OUT/3-venue-chips.xml" | wc -l) <= 1 )) || fail "the West End listing got its own venue chip"
tap_topmost 'text="West End &amp; other"'
sleep 1
grep -q 'text="E2E West End"' <<<"$(dump_ui)" && fail "hiding West End & other left its show in the list"
tap_topmost 'text="West End &amp; other"'
wait_for 'text="E2E West End"' 5 || fail "showing West End & other again didn't bring its show back"
adb shell input swipe 100 "$chip_y" 900 "$chip_y" 300
sleep 1

tap_topmost 'text="E2E Studio"'
sleep 1
capture 2-filtered
grep -q 'text="E2E Opening Soon"' "$OUT/2-filtered.xml" && fail "hiding E2E Studio left its show in the list"
grep -q 'text="E2E On Now"' "$OUT/2-filtered.xml" || fail "hiding E2E Studio also hid another venue's show"
tap_topmost 'text="E2E Studio"'
wait_for 'text="E2E Opening Soon"' 5 || fail "showing E2E Studio again didn't bring its show back"

# Filters that hide every show say so and offer a way out, rather than claiming there are no shows.
tap_topmost 'text="Likely to watch"'
sleep 1
tap_topmost 'text="E2E Playhouse"'
wait_for 'text="No shows match your filters"' 5 || { capture 2-all-filtered; fail "hiding every show didn't point to the filters"; }
capture 2-all-filtered
grep -q 'text="No shows listed right now"' "$OUT/2-all-filtered.xml" && fail "the empty state blamed the data, not the filters"
tap 'text="Clear filters"'
wait_for 'text="E2E Opening Soon"' 5 || fail "Clear filters didn't bring the shows back"
grep -q 'text="E2E On Now"' <<<"$(dump_ui)" || fail "Clear filters didn't bring the picks back"

tap 'text="E2E Later"'
wait_for 'content-desc="Back"' 5 || fail "tapping a show didn't open its screen"
wait_for 'text="E2E note for E2E Later"' 5 || fail "the show screen doesn't show why it's listed"
grep -q 'text="Likely to watch"' <<<"$(dump_ui)" || fail "the show screen of a pick has no Likely to watch tag"
tap 'text="Want to see"'
sleep 1
capture 3-show-marked
tap 'content-desc="Back"'
wait_for 'text="Want to see"' 5 || { capture 4-list-no-chip; fail "the Want to see chip didn't show in the list"; }
capture 4-list-marked

tap 'content-desc="Remind me about shows I want to see"'
wait_for "You'll be reminded" 10 || { capture 5-no-reminder-message; fail "turning on show reminders didn't confirm"; }
capture 5-reminders-on
sleep 2
adb shell dumpsys jobscheduler >"$OUT/jobscheduler.txt"
jobs=$(grep -cE "^ *JOB .*@$APP/androidx.work" "$OUT/jobscheduler.txt" || true)
(( jobs >= 2 )) || fail "expected opening and closing reminders scheduled for E2E Later, found $jobs WorkManager jobs"

tap 'text="E2E Later"'
wait_for 'text="Book tickets"' 5 || fail "the show screen has no Book tickets button"
adb logcat -c
tap 'text="Book tickets"'
sleep 2
adb logcat -d -s ActivityTaskManager >"$OUT/book-tickets-logcat.txt"
grep -q 'act=android.intent.action.VIEW dat=https://example.org/' "$OUT/book-tickets-logcat.txt" ||
    fail "Book tickets didn't open the show's page"
capture 6-book-tickets

# Flag off, installed over the top so the statuses and reminders saved above are still on the device.
./gradlew :composeApp:installDebug -q -PtheatreEnabled=false -PshowsDataUrl="http://localhost:$PORT/shows.json"
requests_before=$(wc -l <"$REQUESTS")
(( requests_before > 0 )) || fail "the app never asked the local server for shows, so the flag-off check would prove nothing"
adb shell am start -S -W -n "$APP/.MainActivity" >/dev/null
wait_for 'text="Library"' 15 || fail "the app didn't open with the theatre flag off"
sleep 5
capture 7-flag-off
grep -q 'text="Theatre"' "$OUT/7-flag-off.xml" && fail "the Theatre tab shows with the flag off"
(( $(wc -l <"$REQUESTS") == requests_before )) || fail "the app fetched shows with the flag off"
adb shell dumpsys jobscheduler >"$OUT/jobscheduler-flag-off.txt"
left=$(grep -cE "^ *JOB .*@$APP/androidx.work" "$OUT/jobscheduler-flag-off.txt" || true)
(( left == 0 )) || fail "$left show reminders are still scheduled with the flag off"

echo "PASS: new shows message held for the tab, filters-hid-everything state cleared, picks first then sections in order, finished run hidden, picks tagged and filterable, West End grouped, venue filter, Want to see saved and shown, $jobs reminders scheduled, Book tickets opens the venue page; with the flag off, no tab, no shows request and no reminders left" | tee "$OUT/result.txt"
