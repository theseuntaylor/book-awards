#!/usr/bin/env bash
# E2E: Home groups each year's books under a heading per award ("Booker Prize", then its books), instead of
# repeating the award on every row.
#
# Ways this can fail, each checked below:
#   1. A year has no award headings: its first entry is a book.
#   2. Rows still repeat the award name, so it shows many times per year instead of once.
#   3. An award's books are split, so its heading shows twice in one year.
#   4. Headings come out of order against the list's sort (Booker, National Book Award, Pulitzer).
#   5. A heading has no books under it (left behind when the filter hides that award).
#   6. Tapping a heading opens a book.
#   7. The other awards' headings are missing further down.
# Maestro (.maestro/award-sections*.yaml) drives the app and covers 6 and 7, and the Booker check of 5;
# this script dumps the screen with `maestro hierarchy` and checks 1-5 in screen order.
#
# Usage: e2e/award-sections.sh android <emulator-serial>
#        e2e/award-sections.sh ios <simulator-udid>
# Clears the app's data. Leaves screenshots, the JUnit reports, hierarchy dumps and result.txt in
# e2e/artifacts/award-sections/<platform>-<timestamp>/.
set -euo pipefail

cd "$(dirname "$0")/.."
[[ $# -eq 2 ]] || { echo "usage: $0 android|ios <device>" >&2; exit 2; }
PLATFORM=$1 DEVICE=$2
APP=com.theseuntaylor.bookawards
OUT="e2e/artifacts/award-sections/$PLATFORM-$(date +%Y%m%d-%H%M%S)"
mkdir -p "$OUT"
OUT_ABS="$PWD/$OUT"

fail() { echo "FAIL: $1" | tee "$OUT/result.txt"; exit 1; }

case $PLATFORM in
    android)
        # ANDROID_SERIAL keeps Gradle from installing on every connected device.
        ANDROID_SERIAL="$DEVICE" ./gradlew :composeApp:installDebug -q
        # Only one UI automation client can use the device; stop the Android CLI's.
        "${ANDROID_HOME:?set ANDROID_HOME}/platform-tools/adb" -s "$DEVICE" shell am force-stop com.android.cli.interact.instrumentation
        ;;
    ios)
        xcodebuild build -project iosApp/iosApp.xcodeproj -scheme iosAppE2E \
            -destination "platform=iOS Simulator,id=$DEVICE" -derivedDataPath iosApp/build/e2e -quiet >"$OUT/xcodebuild.log" 2>&1 \
            || fail "the iOS build failed; see $OUT/xcodebuild.log"
        xcrun simctl boot "$DEVICE" 2>/dev/null || true
        xcrun simctl install "$DEVICE" "$(find iosApp/build/e2e/Build/Products -maxdepth 2 -name '*.app' ! -name '*Runner*' | head -1)"
        ;;
    *) fail "unknown platform $PLATFORM" ;;
esac

run_flow() {
    maestro --device "$DEVICE" test ".maestro/$1.yaml" --format junit --output "$OUT_ABS/$1.junit.xml" \
        --test-output-dir "$OUT_ABS" >"$OUT/$1.log" 2>&1 || fail "$1.yaml failed: $(grep -m1 -iE 'fail|error|not visible|assert' "$OUT/$1.log" || echo "see $OUT/$1.log")"
}

# Checks the visible list in screen order. $1: dump name; $2: an award that must not appear (or "").
check_layout() {
    maestro --device "$DEVICE" hierarchy >"$OUT/$1.json" 2>/dev/null
    python3 - "$OUT/$1.json" "$2" <<'PY' || fail "$(cat "$OUT/check.txt")"
import json, re, sys
dump, hidden = sys.argv[1], sys.argv[2]
AWARDS = ["Booker Prize", "National Book Award for Fiction", "Pulitzer Prize for Fiction"]
labels = []
def walk(node):
    a = node.get("attributes", {})
    text = a.get("text") or a.get("accessibilityText") or ""
    m = re.findall(r"\d+", a.get("bounds", ""))
    if text and len(m) == 4 and "scroll bar" not in (a.get("accessibilityText") or ""):  # iOS reports its position as text
        labels.append((int(m[1]), int(m[0]), text.strip()))
    for child in node.get("children", []):
        walk(child)
raw = open(dump).read()
walk(json.loads(raw[raw.index("{"):]))
labels.sort()
seen, rows = set(), []
for y, x, text in labels:  # one entry per label, top to bottom (iOS reports some twice)
    if (y, text) not in seen:
        seen.add((y, text)); rows.append((y, text))
years = [i for i, (_, t) in enumerate(rows) if re.fullmatch(r"20\d\d", t)]
problems = []
if not years:
    problems.append("no year on screen")
else:
    rows = rows[years[0]:]  # the list only, below the top bar and filter chips
    current_year, awards_in_year = None, []
    previous = None
    for i, (_, t) in enumerate(rows):
        if re.fullmatch(r"20\d\d", t):
            current_year, awards_in_year = t, []
            nxt = next((r for _, r in rows[i + 1:]), None)
            if nxt is not None and nxt not in AWARDS:
                problems.append(f"{t} starts with '{nxt}', not an award heading")          # 1
        elif t in AWARDS:
            if t == hidden:
                problems.append(f"{t} heading shows although it's filtered out")             # 5
            if t in awards_in_year:
                problems.append(f"{t} shows more than once in {current_year}")              # 2, 3
            elif awards_in_year and AWARDS.index(t) < AWARDS.index(awards_in_year[-1]):
                problems.append(f"{t} comes after {awards_in_year[-1]} in {current_year}")  # 4
            awards_in_year.append(t)
            if i + 1 < len(rows) and (rows[i + 1][1] in AWARDS or re.fullmatch(r"20\d\d", rows[i + 1][1])):
                problems.append(f"{t} in {current_year} has no books under it")             # 5
    if not any(t in AWARDS for _, t in rows):
        problems.append("no award heading in the list")
open(sys.argv[1].rsplit("/", 1)[0] + "/check.txt", "w").write("; ".join(problems))
sys.exit(1 if problems else 0)
PY
}

run_flow award-sections
check_layout 5-home-layout ""
run_flow award-sections-filtered
check_layout 6-home-without-booker-layout "Booker Prize"

echo "PASS ($PLATFORM): each year lists its books under one heading per award, in order, with none left empty by the filter" | tee "$OUT/result.txt"
