import XCTest
import MeelanoPreinvoice

/// Exercises the same public module boundary used by the SwiftUI target.
final class PublicEngineAPITests: XCTestCase {
    func testPublicDefaultsAndComputation() {
        var draft = PreinvoiceEngine.Draft()
        var line = PreinvoiceEngine.Line()
        line.qty = 2
        line.price = 100
        line.taxPct = 0
        draft.lines = [line]
        let totals = PreinvoiceEngine.compute(&draft)
        XCTAssertEqual(totals.payable, 200, accuracy: 0.001)
        XCTAssertEqual(draft.lines[0].total, 200, accuracy: 0.001)
        XCTAssertEqual(PreinvoiceEngine.DiscType.rowPercent.fa, "درصد ردیف")
        _ = PreinvoiceEngine.Totals()
        _ = PreinvoiceEngine.Disc(type: .rowPercent, v1: 10, v2: 0, spec: "")
    }
}
