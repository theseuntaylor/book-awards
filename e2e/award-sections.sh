#!/usr/bin/env bash
# E2E: Home heads each award's books in a year with "<year> (<award>)", e.g. "2026 (Booker Prize)", instead
# of a year heading and repeating the award on every row.
#
# Ways this can fail, each checked below:
#   1. The old layout is back: a heading that is just a year, or just an award name.
#   2. Rows still repeat the award name.
#   3. One year's award shows under two headings (its books are split).
#   4. Headings come out of order: years newest first, then Booker, National Book Award, Pulitzer.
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
HEADING = re.compile(r"(20\d\d) \((.+)\)")
first = next((i for i, (_, t) in enumerate(rows) if HEADING.fullmatch(t)), None)
problems, headings = [], []
if first is None:
    problems.append("no '<year> (<award>)' heading on screen")
else:
    rows = rows[first:]  # the list only, below the top bar and filter chips
    for i, (_, t) in enumerate(rows):
        m = HEADING.fullmatch(t)
        if re.fullmatch(r"20\d\d", t):
            problems.append(f"a plain '{t}' year heading")                                     # 1
        elif t in AWARDS:
            problems.append(f"'{t}' shows on its own, as a subheading or on a row")              # 1, 2
        elif m:
            year, award = int(m.group(1)), m.group(2)
            if award not in AWARDS:
                problems.append(f"'{t}' names an unknown award")
                continue
            if award == hidden:
                problems.append(f"'{t}' shows although {award} is filtered out")               # 5
            if (year, award) in headings:
                problems.append(f"'{t}' shows twice")                                            # 3
            elif headings and (year, -AWARDS.index(award)) > (headings[-1][0], -AWARDS.index(headings[-1][1])):
                problems.append(f"'{t}' comes after '{headings[-1][0]} ({headings[-1][1]})'")     # 4
            headings.append((year, award))
            if i + 1 < len(rows) and HEADING.fullmatch(rows[i + 1][1]):
                problems.append(f"'{t}' has no books under it")                                  # 5
open(sys.argv[1].rsplit("/", 1)[0] + "/check.txt", "w").write("; ".join(problems))
sys.exit(1 if problems else 0)
PY
}

run_flow award-sections
check_layout 5-home-layout ""
run_flow award-sections-filtered
check_layout 6-home-without-booker-layout "Booker Prize"

echo "PASS ($PLATFORM): each year lists its books under one heading per award, in order, with none left empty by the filter" | tee "$OUT/result.txt"
