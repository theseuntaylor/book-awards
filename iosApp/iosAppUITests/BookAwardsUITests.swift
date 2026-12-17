import XCTest

/// E2E: Home shows only recent years and links to the Library; Library shelves show covers, scroll sideways
/// and open books; a reading status set on a book shows back on its shelf; the tabs switch. The filter menu's
/// "Winners only" hides every book that didn't win, on Home and in the Library. Theatre lists the
/// test shows e2e/ios.sh serves (e2e/test_shows.py) in sections, tags and filters the Likely to watch picks,
/// groups West End listings in the venue filter, opens a show, and shows a status set on it back in the list.
/// Screenshots are attached to the test result (e2e/ios.sh exports them).
final class BookAwardsUITests: XCTestCase {
    private let app = XCUIApplication()
    private let firstHomeYear = Calendar.current.component(.year, from: Date()) - 2

    override func setUp() {
        continueAfterFailure = false
        app.launchArguments = ["-resetState"]
        // Set by e2e/ios.sh (as TEST_RUNNER_SHOWS_DATA_URL); the app's Debug build reads it in place of the published file.
        if let showsDataUrl = ProcessInfo.processInfo.environment["SHOWS_DATA_URL"] {
            app.launchArguments += ["-showsDataUrl", showsDataUrl]
        }
        app.launch()
    }

    func testHomeLibraryAndBook() {
        // 1. Home: recent years only, ending with a link to the Library.
        XCTAssertTrue(app.navigationBars["Book Awards"].waitForExistence(timeout: 20))
        XCTAssertTrue(app.staticTexts[String(firstHomeYear + 2)].waitForExistence(timeout: 10), "no current-year section on Home")
        screenshot("1-home")

        let libraryLink = app.buttons["Earlier years are in the Library"]
        for _ in 0..<60 where !libraryLink.isHittable { app.swipeUp(velocity: .fast) }
        XCTAssertTrue(libraryLink.isHittable, "Home never reached the Library link")
        XCTAssertFalse(app.staticTexts[String(firstHomeYear - 1)].exists, "Home shows \(firstHomeYear - 1)")
        screenshot("2-home-end")

        // 2. The link opens the Library, starting with the year before Home's window, with covers loading.
        libraryLink.tap()
        XCTAssertTrue(app.navigationBars["Library"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts[String(firstHomeYear - 1)].waitForExistence(timeout: 5))
        let loadedCovers = app.images.matching(NSPredicate(format: "label BEGINSWITH 'Cover of'"))
        XCTAssertTrue(loadedCovers.firstMatch.waitForExistence(timeout: 30), "no covers loaded")
        screenshot("3-library")

        // 3. A shelf scrolls sideways: its first cover moves out of view.
        let firstCover = loadedCovers.firstMatch
        let firstCoverLabel = firstCover.label
        firstCover.swipeLeft()
        XCTAssertFalse(app.images[firstCoverLabel].isHittable, "the shelf didn't scroll sideways")
        screenshot("4-shelf-scrolled")

        // 4. A cover opens its book.
        guard let visibleCover = loadedCovers.allElementsBoundByIndex.first(where: { $0.isHittable }) else {
            return XCTFail("no visible cover to tap")
        }
        let title = String(visibleCover.label.dropFirst("Cover of ".count))
        visibleCover.tap()
        XCTAssertTrue(app.staticTexts["Nominations"].waitForExistence(timeout: 5), "tapping a cover didn't open the book")
        screenshot("5-book")

        // 5. Mark it "Want to read"; the menu button then shows that status.
        app.buttons["reading-status"].tap()
        app.buttons["Want to read"].tap()
        XCTAssertTrue(app.buttons["reading-status"].label.contains("Want to read"))
        screenshot("6-want-to-read")

        // 6. Back to the Library, where the book's card now carries the status.
        app.navigationBars.buttons.firstMatch.tap()
        XCTAssertTrue(app.navigationBars["Library"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Want to read"].waitForExistence(timeout: 5), "no Want to read badge for \(title)")
        screenshot("7-library-with-status")

        // 7. The Home tab goes back to Home.
        app.tabBars.buttons["Home"].tap()
        XCTAssertTrue(app.navigationBars["Book Awards"].waitForExistence(timeout: 5))
    }

    /// A book's "Where to buy" links to Waterstones, Amazon and Daunt Books, and a link opens the shop in
    /// Safari. The links' exact search URLs come from the shared Kotlin code that e2e/buy-links.sh checks.
    func testWhereToBuyLinks() {
        XCTAssertTrue(app.navigationBars["Book Awards"].waitForExistence(timeout: 20))
        // The first book row; the list's first cell is the year header, so match a row by its award.
        let firstBook = app.buttons.matching(NSPredicate(format: "label CONTAINS 'Prize' OR label CONTAINS 'Award'")).firstMatch
        XCTAssertTrue(firstBook.waitForExistence(timeout: 10), "Home has no books")
        firstBook.tap()
        XCTAssertTrue(app.staticTexts["Nominations"].waitForExistence(timeout: 5), "the book didn't open")

        let daunt = app.links["Daunt Books"]
        for _ in 0..<6 where !daunt.isHittable { app.swipeUp() }
        XCTAssertTrue(app.staticTexts["Where to buy"].exists, "the book has no Where to buy section")
        for shop in ["Waterstones", "Amazon", "Daunt Books"] {
            XCTAssertTrue(app.links[shop].exists, "Where to buy has no \(shop) link")
        }
        screenshot("15-where-to-buy")

        daunt.tap()
        let safari = XCUIApplication(bundleIdentifier: "com.apple.mobilesafari")
        XCTAssertTrue(safari.wait(for: .runningForeground, timeout: 15), "Daunt Books didn't open in Safari")
        let address = safari.descendants(matching: .any).matching(NSPredicate(format: "value CONTAINS 'dauntbooks.co.uk'")).firstMatch
        XCTAssertTrue(address.waitForExistence(timeout: 15), "Safari didn't open dauntbooks.co.uk")
        let attachment = XCTAttachment(screenshot: safari.screenshot())
        attachment.name = "16-daunt-in-safari"
        attachment.lifetime = .keepAlways
        add(attachment)

        app.activate()
        XCTAssertTrue(app.staticTexts["Where to buy"].waitForExistence(timeout: 5), "coming back didn't return to the book")
    }

    func testWinnersOnlyFilter() {
        let notWinners = NSPredicate(format: "label IN {'Shortlist', 'Longlist', 'Finalist', 'Nominee'}")
        let nonWinners = app.staticTexts.matching(notWinners)

        // 1. Without the filter, Home has books that didn't win, so the check below means something.
        XCTAssertTrue(app.navigationBars["Book Awards"].waitForExistence(timeout: 20))
        XCTAssertTrue(nonWinners.firstMatch.waitForExistence(timeout: 10), "Home shows no non-winners before filtering")

        // 2. Winners only: no non-winner anywhere on Home, and winners are still there.
        app.buttons["Filter awards"].tap()
        app.buttons["Winners only"].tap()
        XCTAssertTrue(app.staticTexts["Winner"].waitForExistence(timeout: 5), "Home shows no winners with the filter on")
        XCTAssertFalse(nonWinners.firstMatch.exists, "Home still shows a non-winner")
        let libraryLink = app.buttons["Earlier years are in the Library"]
        for _ in 0..<60 where !libraryLink.isHittable {
            app.swipeUp(velocity: .fast)
            XCTAssertFalse(nonWinners.firstMatch.exists, "Home still shows a non-winner after scrolling")
        }
        XCTAssertTrue(libraryLink.isHittable, "Home never reached the Library link")
        screenshot("17-home-winners-only")

        // 3. The filter carries over to the Library, which still has winners to show.
        app.tabBars.buttons["Library"].tap()
        XCTAssertTrue(app.navigationBars["Library"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Winner"].waitForExistence(timeout: 10), "the Library shows no winners")
        for _ in 0..<5 {
            XCTAssertFalse(nonWinners.firstMatch.exists, "the Library still shows a non-winner")
            app.swipeUp()
        }
        screenshot("18-library-winners-only")

        // 4. Switching it off brings the others back.
        app.buttons["Filter awards"].tap()
        app.buttons["Winners only"].tap()
        XCTAssertTrue(nonWinners.firstMatch.waitForExistence(timeout: 5), "non-winners didn't come back")
    }

    func testTheatre() throws {
        guard ProcessInfo.processInfo.environment["SHOWS_DATA_URL"] != nil else {
            throw XCTSkip("Run through e2e/ios.sh, which serves the test shows")
        }
        XCTAssertTrue(app.tabBars.buttons["Theatre"].waitForExistence(timeout: 20))
        app.tabBars.buttons["Theatre"].tap()
        XCTAssertTrue(app.navigationBars["Theatre"].waitForExistence(timeout: 5))

        // 1. Every test show that hasn't ended, the picks first in their own section.
        XCTAssertTrue(app.staticTexts["E2E On Now"].waitForExistence(timeout: 20), "the served test shows never appeared")
        XCTAssertTrue(app.staticTexts["Opening soon"].exists, "no Opening soon section")
        XCTAssertFalse(app.staticTexts["On now"].exists, "a pick is listed again under its dates")
        XCTAssertEqual(app.staticTexts.matching(identifier: "E2E On Now").count, 1, "a pick is listed twice")
        XCTAssertLessThan(app.staticTexts["E2E Later"].frame.minY, app.staticTexts["E2E Opening Soon"].frame.minY, "the picks aren't first")
        XCTAssertEqual(app.staticTexts.matching(identifier: "Likely to watch").count, 3, "expected the section header and two tags")
        XCTAssertTrue(app.staticTexts["E2E Opening Soon"].exists, "an untagged show isn't listed")
        XCTAssertFalse(app.staticTexts["E2E Ended"].exists, "a show that ended is listed")
        screenshot("8-theatre")

        // 2. The Likely to watch filter leaves only the picks, and turning it off brings the rest back.
        filterItem("Likely to watch").tap()
        XCTAssertTrue(app.staticTexts["E2E Opening Soon"].waitForNonExistence(timeout: 5), "the filter left an untagged show")
        XCTAssertFalse(app.staticTexts["E2E West End"].exists, "the filter left an untagged show")
        XCTAssertTrue(app.staticTexts["E2E On Now"].exists, "the filter hid a picked show")
        XCTAssertTrue(app.staticTexts["On now"].exists, "the filtered picks aren't grouped by date")
        screenshot("9-likely-to-watch")

        filterItem("Likely to watch").tap()
        XCTAssertTrue(app.staticTexts["E2E Opening Soon"].waitForExistence(timeout: 5), "turning the filter off didn't bring every show back")

        // 3. West End listings sit under one venue toggle, not their own; hiding it hides only them.
        let westEnd = filterItem("West End & other")
        XCTAssertFalse(menuItems("E2E West End House").firstMatch.exists, "the West End listing got its own venue toggle")
        screenshot("10-filter-menu")
        westEnd.tap()
        XCTAssertTrue(app.staticTexts["E2E West End"].waitForNonExistence(timeout: 5), "hiding West End & other left its show")
        XCTAssertTrue(app.staticTexts["E2E Opening Soon"].exists, "hiding West End & other hid another venue's show")
        filterItem("West End & other").tap()
        XCTAssertTrue(app.staticTexts["E2E West End"].waitForExistence(timeout: 5), "showing West End & other again didn't bring its show back")

        // 4. Open the first show (a pick); it has the tag, a status menu and a Book tickets link.
        // By identifier: in a sectioned List the first cell can be a section header.
        let firstShow = app.descendants(matching: .any).matching(identifier: "show-row").firstMatch
        XCTAssertTrue(firstShow.waitForExistence(timeout: 5), "no show rows")
        firstShow.tap()
        XCTAssertTrue(app.buttons["show-status"].waitForExistence(timeout: 5), "tapping a show didn't open it")
        XCTAssertTrue(app.staticTexts["Likely to watch"].exists, "the show page of a pick has no tag")
        XCTAssertTrue(app.buttons["book-tickets"].exists || app.links["book-tickets"].exists, "no Book tickets link")
        screenshot("11-show")

        app.buttons["show-status"].tap()
        app.buttons["Want to see"].tap()
        XCTAssertTrue(app.buttons["show-status"].label.contains("Want to see"))
        screenshot("12-want-to-see")

        app.navigationBars.buttons.firstMatch.tap()
        XCTAssertTrue(app.navigationBars["Theatre"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Want to see"].waitForExistence(timeout: 5), "no Want to see badge in the list")
        screenshot("13-theatre-with-status")
    }

    /// e2e/ios.sh runs this on a build with the theatre flag off, which is also the default build.
    func testTheatreFlagOff() {
        XCTAssertTrue(app.tabBars.buttons["Library"].waitForExistence(timeout: 20))
        XCTAssertTrue(app.staticTexts[String(firstHomeYear + 2)].waitForExistence(timeout: 10), "no current-year section on Home")
        // Long enough for the launch fetch of shows to have happened if it was going to.
        sleep(5)
        XCTAssertFalse(app.tabBars.buttons["Theatre"].exists, "the Theatre tab shows with the flag off")
        XCTAssertEqual(app.tabBars.buttons.count, 2)
        screenshot("14-theatre-flag-off")
    }

    /// Menu items show up as buttons or switches depending on the iOS version; the list's own chips are static texts.
    private func menuItems(_ label: String) -> XCUIElementQuery {
        app.descendants(matching: .any).matching(NSPredicate(
            format: "label == %@ AND (elementType == %d OR elementType == %d)",
            label, XCUIElement.ElementType.button.rawValue, XCUIElement.ElementType.switch.rawValue))
    }

    /// Opens the Theatre filter menu and returns one of its items.
    private func filterItem(_ label: String) -> XCUIElement {
        app.buttons["Filter shows"].tap()
        let item = menuItems(label).firstMatch
        XCTAssertTrue(item.waitForExistence(timeout: 5), "no \(label) in the filter menu")
        return item
    }

    private func screenshot(_ name: String) {
        let attachment = XCTAttachment(screenshot: app.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
