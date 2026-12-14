#!/usr/bin/env bash
# Maestro E2E: the Winners filter hides every book that didn't win, on Home and in the Library, and clearing
# it brings them back (flow: e2e/maestro/winners-filter.yaml).
# Usage: e2e/maestro-winners-filter.sh android [device-serial]   (defaults to the only connected device)
#        e2e/maestro-winners-filter.sh ios <simulator-udid>
# Android: installs the debug build on that device only. iOS: builds the iosAppE2E scheme.
# Leaves screenshots, Maestro's logs, a JUnit report and result.txt in
# e2e/artifacts/maestro-winners-filter/<platform>-<timestamp>/.
# On a physical Android phone, backs up the app's data first and restores it at the end.
set -euo pipefail

cd "$(dirname "$0")/.."
[[ $# -ge 1 ]] || { echo "usage: $0 android [serial] | ios <udid>" >&2; exit 2; }
PLATFORM=$1
MAESTRO="$(command -v maestro || echo "$HOME/.maestro/bin/maestro")"
[[ -x "$MAESTRO" ]] || { echo "Maestro isn't installed: curl -fsSL https://get.maestro.mobile.dev | bash"; exit 1; }

APP=com.theseuntaylor.bookawards
FLOW=e2e/maestro/winners-filter.yaml
OUT="e2e/artifacts/maestro-winners-filter/$PLATFORM-$(date +%Y%m%d-%H%M%S)"
mkdir -p "$OUT"
fail() { echo "FAIL: $1" | tee "$OUT/result.txt"; exit 1; }

run_flow() {
    local status=0
    "$MAESTRO" test --device "$1" --format junit --output "$OUT/report.xml" \
        --test-output-dir "$OUT" --debug-output "$OUT/debug" --flatten-debug-output "$FLOW" >"$OUT/maestro.log" 2>&1 || status=$?
    # The flow's own screenshots, named as the old e2e/winners-filter.sh named them, in one folder.
    mkdir -p "$OUT/screenshots"
    find "$OUT/debug" -path '*takeScreenshot*' -name '*.png' -exec mv {} "$OUT/screenshots/" \; 2>/dev/null || true
    (( status == 0 )) ||
        fail "the Maestro flow failed: $(grep -m1 -E 'FAILED|not visible|Assertion' "$OUT/maestro.log" || echo "see $OUT/maestro.log")"
}

if [[ $PLATFORM == ios ]]; then
    [[ $# -ge 2 ]] || { echo "usage: $0 ios <simulator-udid>" >&2; exit 2; }
    UDID=$2
    # The committed project, not a regenerated one; the build goes outside the artifacts.
    xcodebuild build -project iosApp/iosApp.xcodeproj -scheme iosAppE2E \
        -destination "platform=iOS Simulator,id=$UDID" -derivedDataPath iosApp/build/e2e -quiet >"$OUT/xcodebuild.log" 2>&1 ||
        fail "the iOS build failed; see $OUT/xcodebuild.log"
    xcrun simctl boot "$UDID" 2>/dev/null || true
    xcrun simctl install "$UDID" "$(find iosApp/build/e2e/Build/Products -maxdepth 2 -name '*.app' ! -name '*Runner*' | head -1)"
    run_flow "$UDID"
    echo "PASS: Winners only hides every non-winner on Home and in the Library, and clearing it brings them back, on $UDID" | tee "$OUT/result.txt"
    exit 0
fi

[[ $PLATFORM == android ]] || { echo "usage: $0 android [serial] | ios <udid>" >&2; exit 2; }
ADB="${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb"
adb() { "$ADB" "$@"; }
if [[ $# -ge 2 ]]; then export ANDROID_SERIAL="$2"; fi
SERIAL="${ANDROID_SERIAL:-$(adb get-serialno)}"
export ANDROID_SERIAL="$SERIAL" # Gradle's installDebug and adb both honour it, so other devices are left alone.

# A locked phone shows Maestro only the lock screen. Waking an emulator dismisses it; a phone with a PIN needs a person.
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
sleep 1
adb shell dumpsys window | grep -q 'isKeyguardShowing=true' && { echo "$SERIAL is locked: unlock it and run again."; exit 1; }

# The user's own data on a physical phone survives the run. Emulators are treated as disposable.
BACKUP=""
if [[ "$SERIAL" != emulator-* ]] && adb shell pm path "$APP" >/dev/null 2>&1; then
    # Kept outside the repo so the user's data never lands in a commit with the artifacts.
    BACKUP="$(mktemp -d)/$APP-data.tar"
    adb shell am force-stop "$APP"
    adb exec-out run-as "$APP" tar cf - . >"$BACKUP" 2>/dev/null && tar tf "$BACKUP" >/dev/null 2>&1 ||
        { rm -f "$BACKUP"; echo "Can't back up $APP's data on $SERIAL (run-as needs a debug build); not clearing it."; exit 1; }
fi

cleanup() {
    adb shell pm clear "$APP" >/dev/null 2>&1 || true
    if [[ -n "$BACKUP" ]]; then
        adb exec-in run-as "$APP" tar xf - <"$BACKUP" && echo "Restored $APP's data on $SERIAL" ||
            echo "warning: couldn't restore $APP's data; the backup is at $BACKUP"
    fi
}
trap cleanup EXIT

./gradlew :composeApp:installDebug -q
adb shell pm clear "$APP" >/dev/null

# Only one UI automation client can attach at a time; the Android CLI's helper holds it until stopped.
adb shell am force-stop com.android.cli.interact.instrumentation >/dev/null 2>&1 || true

run_flow "$SERIAL"

echo "PASS: Winners hides every non-winner on Home and in the Library, and clearing it brings them back, on $SERIAL ($(adb shell getprop ro.product.model | tr -d '\r'))" | tee "$OUT/result.txt"
