import XCTest

@MainActor
final class WaystoneSmokeTests: XCTestCase {
    private let app = XCUIApplication()
    private let relay = "RELAY  ▾"
    private let annex = "ANNEX  ▾"
    private let inactive = "Relay Switch · not acquired"
    private let active = "Relay Switch · acquired"

    private func slot(_ id: String, name: String, pack: String = "PackRuntimeSmoke",
                      port: UInt16? = nil) throws -> [String: Any] {
        let path = try XCTUnwrap(Bundle(for: Self.self).path(forResource: pack, ofType: "zip"))
        return [
            "id": id, "displayName": name, "customName": true,
            "lastUsedEpochMillis": id == "relay" ? 2 : 1, "serverProtocol": "ws://",
            "server": port == nil ? "" : "127.0.0.1", "port": port.map(String.init) ?? "",
            "username": port == nil ? "" : "Smoke", "password": "", "trackerMode": "PopTracker",
            "packagePath": path, "packageName": pack + ".zip"
        ]
    }

    private func launch(secondGame: Bool = false, largeText: Bool = false, port: UInt16? = nil) throws {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .portrait
        var slots = ["relay": try slot("relay", name: "Relay slot", port: port)]
        if secondGame {
            slots["clock"] = try slot("clock", name: "Clock slot", pack: "ClockTower")
        }
        // NSArgumentDomain parses property lists. Quote the JSON as a string for the session store.
        let data = try JSONSerialization.data(withJSONObject: slots)
        let argument = try JSONEncoder().encode(String(decoding: data, as: UTF8.self))
        app.launchArguments = ["-AppleLanguages", "(en)", "-AppleLocale", "en_US",
                               "-onboarding-dismissed", "YES",
                               "-tracker-saved-sessions", String(decoding: argument, as: UTF8.self)]
        if largeText {
            app.launchArguments += ["-UIPreferredContentSizeCategoryName", UIContentSizeCategory.accessibilityMedium.rawValue]
        }
        app.launch()
        expect("Relay slot")
    }

    private func element(_ label: String) -> XCUIElement {
        app.descendants(matching: .any)
            .matching(NSPredicate(format: "label ==[c] %@ OR label BEGINSWITH[c] %@", label, label + ",")).firstMatch
    }

    private func expect(_ label: String, file: StaticString = #filePath, line: UInt = #line) {
        XCTAssertTrue(element(label).waitForExistence(timeout: 15), "Missing \(label)", file: file, line: line)
    }

    private func tap(_ label: String, file: StaticString = #filePath, line: UInt = #line) {
        let control = element(label)
        expect(label, file: file, line: line)
        for _ in 0..<4 {
            if control.isHittable { break }
            app.swipeUp()
        }
        XCTAssertTrue(control.isHittable, "Cannot tap \(label)", file: file, line: line)
        control.tap()
    }

    private func scrollTo(_ label: String) {
        for _ in 0..<5 {
            if element(label).exists && element(label).isHittable { break }
            app.swipeUp()
        }
        expect(label)
    }

    private func scrollToTap(_ label: String) {
        scrollTo(label)
        element(label).tap()
    }

    private func rotate(_ orientation: UIDeviceOrientation) {
        XCUIDevice.shared.orientation = orientation
        let window = app.windows.firstMatch
        let rotated = NSPredicate { _, _ in
            (window.frame.width > window.frame.height) == orientation.isLandscape
        }
        let expectation = XCTNSPredicateExpectation(predicate: rotated, object: window)
        XCTAssertEqual(XCTWaiter.wait(for: [expectation], timeout: 10), .completed)
    }

    private func open(_ name: String = "Relay slot") {
        tap(name)
        tap("Open slot")
    }

    private func exitTracker() {
        tap("Settings")
        scrollToTap("Back to saved slots")
        expect("New slot")
    }

    private func background() {
        // Home can leave Waystone visible on a second display. Switch apps and verify
        // that Waystone actually entered the background before testing recovery.
        XCUIApplication(bundleIdentifier: "com.apple.Preferences").activate()
        XCTAssertTrue(app.wait(for: .runningBackground, timeout: 8) ||
                      app.state == .runningBackgroundSuspended)
    }

    // Some Compose popups appear as an unlabeled layer in the simulator. Target a fixture
    // row relative to its button when needed, then verify the resulting selection.
    private func selectRow(_ label: String, above anchor: CGRect, fromBottom row: Int) {
        if element(label).exists {
            element(label).tap()
        } else {
            let offset = CGVector(dx: anchor.minX + 48, dy: anchor.minY - 32 - CGFloat(row) * 48)
            app.coordinate(withNormalizedOffset: .zero).withOffset(offset).tap()
        }
    }

    private func selectBelow(_ button: String, label: String, row: Int) {
        let anchor = element(button).frame
        tap(button)
        if element(label).exists {
            element(label).tap()
        } else {
            let offset = CGVector(dx: anchor.minX + 32, dy: anchor.maxY + 32 + CGFloat(row) * 48)
            app.coordinate(withNormalizedOffset: .zero).withOffset(offset).tap()
        }
    }

    func testMarkerAndBackground() throws {
        try launch()
        open()
        expect(relay)
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        expect("Cabinet Check")
        rotate(.landscapeLeft)
        expect("Cabinet Check")
        tap("Complete ✔️")
        expect("Reset")
        tap("Reset")
        expect("Complete ✔️")
        tap("Close")
        tap("Items")
        tap(inactive)
        tap("On")
        expect(active)
        background()
        XCUIDevice.shared.orientation = .portrait
        app.activate()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 10))
        expect(active)
        tap("Checks")
        expect("Cabinet Check")
        tap("Items")
        tap(active)
        tap("Off")
        expect(inactive)
    }

    func testSlotSwitchAndLoadingRotation() throws {
        try launch(secondGame: true)
        open()
        rotate(.landscapeLeft)
        expect(relay)
        rotate(.portrait)
        tap("Items")
        expect(inactive)
        exitTracker()
        open("Clock slot")
        expect("Brass Key · not acquired")
        XCTAssertFalse(element("Map").exists)
        XCTAssertFalse(element(inactive).exists)
        tap("Brass Key · not acquired")
        tap("On")
        expect("Brass Key · acquired")
        exitTracker()
        open()
        expect(relay)
        tap("Items")
        expect(inactive)
        XCTAssertFalse(element("Brass Key · acquired").exists)
    }

    func testSlotDialogAndVariant() throws {
        try launch()
        tap("Relay slot")
        tap("Slot actions")
        tap("Delete")
        expect("Delete saved slot?")
        rotate(.landscapeLeft)
        tap("Cancel")
        rotate(.portrait)
        expect("Open slot")
        selectBelow("Slot actions", label: "Edit connection", row: 0)
        expect("Variant: Map Tracker")
        rotate(.landscapeLeft)
        rotate(.portrait)
        selectBelow("Variant: Map Tracker", label: "Items Only", row: 1)
        expect("Variant: Items Only")
        scrollToTap("Start offline")
        expect(inactive)
        XCTAssertFalse(element("Map").exists)
        XCTAssertFalse(element("Checks").exists)
        tap(inactive)
        tap("On")
        expect(active)
    }

    func testReconnect() throws {
        let room = try SmokeRoom()
        defer { room.stop() }
        try launch(port: room.start())
        tap("Relay slot")
        tap("Connect")
        expect(relay)
        tap("Items")
        expect(inactive)
        background()
        room.disconnect()
        app.activate()
        tap("Reconnect")
        expect("Edit connection")
        app.buttons.matching(NSPredicate(format: "label ==[c] 'Reconnect'")).firstMatch.tap()
        tap("Text client")
        expect("Hint")
        XCTAssertTrue(element("Hint").isEnabled)
        room.verify(2)
        XCTAssertFalse(element("Reconnect").exists)
    }

    func testRapidNavigation() throws {
        try launch()
        open()
        expect(relay)
        let anchor = element(relay).frame
        for _ in 0..<3 {
            element(relay).tap()
            selectRow("annex", above: anchor, fromBottom: 0)
            element(annex).tap()
            selectRow("relay", above: anchor, fromBottom: 1)
            element("Items").tap()
            element("Checks").tap()
            element("Map").tap()
        }
        expect(relay)
        tap("Items")
        expect(inactive)
    }

    func testSmallScreenLargeText() throws {
        try launch(largeText: true)
        open()
        expect(relay)
        tap("Items")
        tap(inactive)
        tap("On")
        expect(active)
        tap("Checks")
        expect("Cabinet Check")
        tap("Map")
        expect(relay)
    }

    func testMapRotation() throws {
        defer { XCUIDevice.shared.orientation = .portrait }
        for start: UIDeviceOrientation in [.portrait, .landscapeLeft] {
            try launch()
            rotate(start)
            open()
            XCTAssertTrue(element("RELAY  ▾").waitForExistence(timeout: 30))
            let initialAnchor = element("RELAY  ▾").frame
            rotate(start.isPortrait ? .landscapeLeft : .portrait)
            let rotatedAnchor = element("RELAY  ▾").frame
            tap("RELAY  ▾")
            selectRow("annex", above: rotatedAnchor, fromBottom: 0)
            XCTAssertTrue(element("ANNEX  ▾").waitForExistence(timeout: 10))
            tap("Items")
            tap("Map")
            tap("ANNEX  ▾")
            rotate(start)
            selectRow("relay", above: initialAnchor, fromBottom: 1)
            XCTAssertTrue(element("RELAY  ▾").waitForExistence(timeout: 10))
            tap("Checks")
            tap("Filters")
            XCTAssertTrue(element("Filters").waitForNonExistence(timeout: 5))
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.1, dy: 0.9)).tap()
            XCTAssertTrue(element("Filters").waitForExistence(timeout: 5))
            app.terminate()
        }
    }

    private func revealImportButton() {
        expect("Choose a game")
        // A center swipe scrolls the nested catalog. Drag along the outer card margin.
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.06, dy: 0.8))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.06, dy: 0.25))
        for _ in 0..<3 {
            let button = element("Import tracker file")
            if button.exists && button.isHittable { return }
            start.press(forDuration: 0.1, thenDragTo: end)
        }
        XCTFail("Cannot reach Import tracker file")
    }

    func testLaunchPickerAndRestore() {
        continueAfterFailure = false
        app.launchArguments = ["-AppleLanguages", "(en)", "-AppleLocale", "en_US"]

        XCUIDevice.shared.orientation = .portrait
        app.launch()
        expect("Getting started")
        rotate(.landscapeLeft)
        expect("Getting started")
        rotate(.portrait)
        scrollToTap("Get started")
        tap("New slot")
        revealImportButton()
        tap("Import tracker file")
        // The system picker moves its dismissal control as the document browser loads.
        let cancel = app.buttons.matching(
            NSPredicate(format: "label IN %@", ["Cancel", "Close"])
        ).firstMatch
        XCTAssertTrue(cancel.wait(for: \.isHittable, toEqual: true, timeout: 25), "Document picker did not open")
        cancel.tap()
        XCTAssertTrue(cancel.waitForNonExistence(timeout: 10))
        background()
        app.activate()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 15))

        app.terminate()
        app.launch()
        XCTAssertTrue(element("New slot").waitForExistence(timeout: 30))
        XCTAssertFalse(element("Get started").exists, "Onboarding dismissal was lost")
        tap("New slot")
        revealImportButton()
    }
}
