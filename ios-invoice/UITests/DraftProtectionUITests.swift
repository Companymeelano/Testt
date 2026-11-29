import XCTest

final class DraftProtectionUITests: XCTestCase {
    func testUnsavedDraftCanBeKeptOrDiscarded() {
        let app = XCUIApplication()
        app.launch()
        let fresh = app.buttons["پیش‌فاکتور تازه"]
        XCTAssertTrue(fresh.waitForExistence(timeout: 20))
        fresh.tap()
        XCTAssertFalse(app.alerts["تغییرات ذخیره‌نشده"].exists, "A clean draft must not prompt")

        let supplier = app.textFields["نام فروشنده"]
        XCTAssertTrue(supplier.waitForExistence(timeout: 10))
        supplier.tap()
        supplier.typeText("Test Seller")
        fresh.tap()
        let alert = app.alerts["تغییرات ذخیره‌نشده"]
        XCTAssertTrue(alert.waitForExistence(timeout: 10), "Unsaved data must prompt")
        alert.buttons["انصراف"].tap()
        XCTAssertEqual(supplier.value as? String, "Test Seller")

        fresh.tap()
        XCTAssertTrue(alert.waitForExistence(timeout: 10))
        alert.buttons["دور ریختن تغییرات"].tap()
        XCTAssertNotEqual(supplier.value as? String, "Test Seller")
        fresh.tap()
        XCTAssertFalse(alert.exists, "The replacement draft should be clean")
    }
}
