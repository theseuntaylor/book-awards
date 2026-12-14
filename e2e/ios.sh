#!/usr/bin/env bash
# E2E (iOS): runs the SwiftUI app's UI test (iosApp/iosAppUITests) on a simulator: Home's recent years and
# Library link, the Library's cover shelves, opening a book, setting a reading status, the tabs, the
# "Winners only" filter and the Theatre tab (sections, the Likely to watch tag and filter, West End grouping, opening a show, setting its
# status) against test shows served locally (e2e/test_shows.py), passed to the app's Debug build as -showsDataUrl.
# Then rebuilds with the theatreEnabled flag off and checks there's no Theatre tab and no request for shows.
# Usage: e2e/ios.sh [simulator-udid]   (defaults to the newest available iPhone simulator)
# Leaves the test result bundle, the exported screenshots, the build log, the served shows, the request log and
# result.txt in e2e/artifacts/ios/<timestamp>/.
set -euo pipefail

cd "$(dirname "$0")/.."
OUT="e2e/artifacts/ios/$(date +%Y%m%d-%H%M%S)"
mkdir -p "$OUT"

udid="${1:-$(xcrun simctl list devices available | grep -E '^\s+iPhone' | tail -1 | grep -oE '[0-9A-F-]{36}')}"
[[ -n "$udid" ]] || { echo "FAIL: no iPhone simulator available" | tee "$OUT/result.txt"; exit 1; }

(cd iosApp && xcodegen generate --quiet)

PORT=8767
python3 e2e/test_shows.py >"$OUT/served-shows.json"
touch "$OUT/requests.log"
python3 e2e/serve_awards.py "$PORT" "$OUT/served-shows.json" "$OUT/requests.log" /shows.json & server_pid=$!
trap 'kill "$server_pid" 2>/dev/null || true' EXIT
sleep 1

# Builds and tests with the theatre flag set to $1, naming the outputs with suffix $2; the rest go to xcodebuild.
# A build setting reaches the Gradle build phase's environment, where Gradle reads it as a project property.
OFF_TEST=iosAppUITests/BookAwardsUITests/testTheatreFlagOff
run_tests() {
    local suffix="$2"
    status=0
    # TEST_RUNNER_-prefixed environment variables reach the UI test process (minus the prefix); as an xcodebuild
    # argument it would only be a build setting.
    TEST_RUNNER_SHOWS_DATA_URL="http://127.0.0.1:$PORT/shows.json" xcodebuild test \
        "ORG_GRADLE_PROJECT_theatreEnabled=$1" \
        -project iosApp/iosApp.xcodeproj \
        -scheme iosAppE2E \
        -destination "platform=iOS Simulator,id=$udid" \
        "${@:3}" \
        -resultBundlePath "$OUT/result$suffix.xcresult" >"$OUT/xcodebuild$suffix.log" 2>&1 || status=$?

    xcrun xcresulttool export attachments --path "$OUT/result$suffix.xcresult" --output-path "$OUT/screenshots$suffix" >/dev/null 2>&1 || true
    # Keep the test's named screenshots (e.g. 3-library.png), dropping XCTest's automatic UI snapshots.
    python3 - "$OUT/screenshots$suffix" <<'EOF' || true
import json, os, re, sys
folder = sys.argv[1]
for test in json.load(open(os.path.join(folder, "manifest.json"))):
    for attachment in test.get("attachments", []):
        name, exported = attachment.get("suggestedHumanReadableName", ""), attachment["exportedFileName"]
        match = re.match(r"(\d+-[a-z-]+)_", name)
        path = os.path.join(folder, exported)
        if match: os.rename(path, os.path.join(folder, match.group(1) + ".png"))
        elif os.path.exists(path): os.remove(path)
EOF

    # A skipped test would otherwise pass silently (testTheatre skips when it gets no test shows).
    if [[ $status -eq 0 ]] && grep -qE "with [1-9][0-9]* tests? skipped" "$OUT/xcodebuild$suffix.log"; then
        echo "FAIL: a UI test was skipped: $(grep -m1 'Test skipped' "$OUT/xcodebuild$suffix.log" | sed 's/.*Test skipped - //')" | tee "$OUT/result.txt"
        exit 1
    fi
    if [[ $status -ne 0 ]]; then
        failure=$(grep -E "error: -\[|error:|XCTAssert|failed \(" "$OUT/xcodebuild$suffix.log" | head -3 || true)
        echo "FAIL: ${failure:-the UI test run failed; see $OUT/xcodebuild$suffix.log}" | tee "$OUT/result.txt"
        exit 1
    fi
}

run_tests true "" "-skip-testing:$OFF_TEST"
requests_before=$(wc -l <"$OUT/requests.log")
run_tests false "-flag-off" "-only-testing:$OFF_TEST"
if (( requests_before == 0 || $(wc -l <"$OUT/requests.log") != requests_before )); then
    echo "FAIL: the app fetched shows with the theatre flag off (or never did with it on); see $OUT/requests.log" | tee "$OUT/result.txt"
    exit 1
fi
echo "PASS: Home shows recent years and links to the Library; covers load on sideways-scrolling shelves; a book opens, takes a reading status that shows on its shelf; tabs switch; Winners only hides every non-winner on Home and in the Library; Theatre lists test shows in sections, tags and filters the picks, groups the West End, opens one, and shows its status in the list; with the flag off, no Theatre tab and no shows request" | tee "$OUT/result.txt"
