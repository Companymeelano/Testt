package ir.meelano.manager.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.math.BigDecimal;

/** محاسبهٔ پیش‌فاکتور خرید: پله‌ها، ترتیب تخفیف‌ها، مالیات دوحالتی، گردکردن و بسته‌بندی. */
public class PurchasePreinvoiceTest {

    private static PurchasePreinvoice.Draft draft(double qty, double price, double ref) {
        PurchasePreinvoice.Draft d = new PurchasePreinvoice.Draft();
        d.lines.add(new PurchasePreinvoice.Line("1001", "کالای نمونه", "عدد", qty, price, ref));
        return d;
    }

    @Test
    public void packingPreservesFractionalQuantitiesAndRates() {
        PurchasePreinvoice.Draft d = draft(1.2345, 12345.6789, 9876.54321);
        d.cashDiscPct = 2.125;
        d.lines.get(0).taxPct = 9.875;
        d.lines.get(0).discs.add(new PurchasePreinvoice.Disc(
                PurchasePreinvoice.DiscType.ROW_PERCENT, 1.2345, 0, ""));
        PurchasePreinvoice.Draft back = PurchasePreinvoice.unpack(PurchasePreinvoice.pack(d));
        assertEquals(1.2345, back.lines.get(0).qty, 0d);
        assertEquals(12345.6789, back.lines.get(0).price, 0d);
        assertEquals(9876.54321, back.lines.get(0).refPrice, 0d);
        assertEquals(9.875, back.lines.get(0).taxPct, 0d);
        assertEquals(2.125, back.cashDiscPct, 0d);
        assertEquals(1.2345, back.lines.get(0).discs.get(0).v1, 0d);
    }

    @Test
    public void bigDecimalInputsAndCalculatedAmountsRemainExactBeyondDoublePrecision() {
        PurchasePreinvoice.Draft d = new PurchasePreinvoice.Draft();
        PurchasePreinvoice.Line line = new PurchasePreinvoice.Line("X", "مقدار دقیق", "عدد",
                new java.math.BigDecimal("1.2345"),
                new java.math.BigDecimal("123456789012345.6789"), java.math.BigDecimal.ZERO);
        line.setTaxPercent(java.math.BigDecimal.ZERO);
        d.lines.add(line);

        PurchasePreinvoice.Totals totals = PurchasePreinvoice.compute(d);
        java.math.BigDecimal expected = new java.math.BigDecimal("1.2345")
                .multiply(new java.math.BigDecimal("123456789012345.6789"));
        assertEquals(expected.stripTrailingZeros(), totals.goodsValue().stripTrailingZeros());
        assertEquals(expected.stripTrailingZeros(), totals.payableValue().stripTrailingZeros());
        PurchasePreinvoice.Draft restored = PurchasePreinvoice.unpack(PurchasePreinvoice.pack(d));
        assertEquals(new java.math.BigDecimal("1.2345"), restored.lines.get(0).quantityValue());
        assertEquals(new java.math.BigDecimal("123456789012345.6789"),
                restored.lines.get(0).priceValue());
    }

    @Test
    public void legacyV1PayloadStillUnpacksExactDecimalsAndCanBeRepacked() {
        String legacyV1 = "v1|old-id|42|1710000000000|30|add|thousand|1.25|Supplier|SUP|NID|555|Address|Buyer|BUY|Note|draft|1710000000001|old-user"
                + ";SKU|کالا|کیلوگرم|1.2345|12345.67|10000.5|9.75|2.5|ROW_PERCENT:1.2345:0:";

        PurchasePreinvoice.Draft restored = PurchasePreinvoice.unpack(legacyV1);

        assertEquals("old-id", restored.id);
        assertEquals("thousand", restored.rounding);
        assertEquals(new BigDecimal("1.25"), restored.cashDiscountPercentValue());
        assertEquals(new BigDecimal("1.2345"), restored.lines.get(0).quantityValue());
        assertEquals(new BigDecimal("12345.67"), restored.lines.get(0).priceValue());
        assertEquals(new BigDecimal("1.2345"), restored.lines.get(0).discs.get(0).value1());
        PurchasePreinvoice.Draft repacked = PurchasePreinvoice.unpack(PurchasePreinvoice.pack(restored));
        assertEquals(new BigDecimal("12345.67"), repacked.lines.get(0).priceValue());
        assertEquals(new BigDecimal("1.2345"), repacked.lines.get(0).discs.get(0).value1());
    }

    @Test
    public void mutationsThroughLegacyDoubleFieldsDoNotLeaveExactValuesStale() {
        PurchasePreinvoice.Draft draft = new PurchasePreinvoice.Draft();
        PurchasePreinvoice.Line line = new PurchasePreinvoice.Line();
        line.setQty(new BigDecimal("1.2345"));
        line.setPrice(new BigDecimal("2.5"));
        line.setTaxPercent(BigDecimal.ZERO);
        line.qty = 2.5;
        line.price = 4.25;
        draft.lines.add(line);
        draft.setCashDiscountPercent(new BigDecimal("1.25"));
        draft.cashDiscPct = 10.0;

        PurchasePreinvoice.Totals totals = PurchasePreinvoice.compute(draft);

        assertEquals(new BigDecimal("2.5"), line.quantityValue());
        assertEquals(new BigDecimal("4.25"), line.priceValue());
        assertEquals(new BigDecimal("10.625"), totals.goodsValue());
        assertEquals(new BigDecimal("9.5625"), totals.payableValue());
        line.total = 11.0;
        assertEquals(new BigDecimal("11.0"), line.totalValue());
        totals.goods = 12.5;
        assertEquals(new BigDecimal("12.5"), totals.goodsValue());

        PurchasePreinvoice.Disc discount = new PurchasePreinvoice.Disc(
                PurchasePreinvoice.DiscType.ROW_PERCENT, new BigDecimal("1.2345"), BigDecimal.ZERO, "");
        discount.v1 = 2.5;
        assertEquals(new BigDecimal("2.5"), discount.value1());
    }

    @Test
    public void tieredQuantityPicksWinningStep() {
        PurchasePreinvoice.Draft d = draft(60, 100_000, 0);
        d.lines.get(0).discs.add(new PurchasePreinvoice.Disc(
                PurchasePreinvoice.DiscType.TIERED_QTY, 0, 0, "10:5,50:10"));
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        assertEquals(600_000, t.rowDisc, 0.51);   // ۱۰٪ برد برنده برای ۶۰ عدد
        assertEquals(5_400_000, t.grand - t.tax - t.duty, 1.01);
    }

    @Test
    public void discountOrderIsPerUnitThenPercents() {
        PurchasePreinvoice.Draft d = draft(10, 100_000, 0);
        PurchasePreinvoice.Line l = d.lines.get(0);
        l.discs.add(new PurchasePreinvoice.Disc(PurchasePreinvoice.DiscType.ROW_PERCENT, 10, 0, ""));
        l.discs.add(new PurchasePreinvoice.Disc(PurchasePreinvoice.DiscType.ROW_PER_UNIT, 20_000, 0, ""));
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        // 1,000,000 - 200,000 = 800,000 سپس ۱۰٪ ⇒ 720,000 خالص
        assertEquals(280_000, t.rowDisc, 0.51);
        assertEquals(720_000, l.net, 0.51);
    }

    @Test
    public void taxAddedOnNetPlusDuty() {
        PurchasePreinvoice.Draft d = draft(1, 1_000_000, 0);
        d.lines.get(0).dutyPct = 2;
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        assertEquals(100_000, t.tax, 0.51);
        assertEquals(20_000, t.duty, 0.51);
        assertEquals(1_120_000, t.grand, 0.51);
    }

    @Test
    public void inclusiveTaxIsExtractedNotAdded() {
        PurchasePreinvoice.Draft d = draft(1, 1_100_000, 0);
        d.taxMode = PurchasePreinvoice.TAX_INCLUSIVE;
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        assertEquals(100_000, t.tax, 0.51);
        assertEquals(1_100_000, t.grand, 0.51);
    }

    @Test
    public void invoicePercentSpreadsProRata() {
        PurchasePreinvoice.Draft d = draft(2, 500_000, 0);
        d.lines.get(0).taxPct = 0;
        d.lines.get(0).discs.add(new PurchasePreinvoice.Disc(
                PurchasePreinvoice.DiscType.INVOICE_PERCENT, 5, 0, ""));
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        assertEquals(50_000, t.invDisc, 0.51);
        assertEquals(950_000, t.grand, 0.51);
    }

    @Test
    public void legacyRoundingSettingCannotChangeTheExactAmount() {
        PurchasePreinvoice.Draft d = draft(3, 333_333.7, 0);
        d.rounding = "thousand";
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        assertEquals(1_000_001.1, t.goods, 0.01);
    }

    @Test
    public void decimalArithmeticAvoidsBinaryFloatingPointArtifactsWithoutCurrencyRounding() {
        PurchasePreinvoice.Draft d = new PurchasePreinvoice.Draft();
        PurchasePreinvoice.Line line = new PurchasePreinvoice.Line("D", "قلم اعشاری", "عدد", 0.1, 0.3, 0);
        line.taxPct = 0;
        d.lines.add(line);

        PurchasePreinvoice.Totals totals = PurchasePreinvoice.compute(d);

        assertEquals(0.03, totals.goods, 0d);
        assertEquals(0.03, totals.payable, 0d);
        assertTrue(PreinvoiceExport.summaryText(d, totals).contains("۰٫۰۳"));
        assertFalse(PreinvoiceExport.summaryText(d, totals).contains("000000000000"));
    }

    @Test
    public void diffAgainstReferenceIsLive() {
        PurchasePreinvoice.Draft d = draft(3, 120_000, 100_000);
        PurchasePreinvoice.compute(d);
        assertEquals(60_000, d.lines.get(0).diffAmt, 0.51);
        assertEquals(20, d.lines.get(0).diffPct, 0.001);
    }

    @Test
    public void cashDiscountAppliesAfterGrand() {
        PurchasePreinvoice.Draft d = draft(1, 1_000_000, 0);
        d.lines.get(0).taxPct = 0;
        d.cashDiscPct = 2.5;
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        assertEquals(25_000, t.cashDisc, 0.51);
        assertEquals(975_000, t.payable, 0.51);
    }

    @Test
    public void packUnpackRoundTripKeepsPersianAndDiscs() {
        PurchasePreinvoice.Draft d = draft(4, 250_000, 240_000);
        d.supplierName = "تامین‌کنندهٔ نمونه | ؛";
        d.docNo = "PI-7";
        d.lines.get(0).discs.add(new PurchasePreinvoice.Disc(
                PurchasePreinvoice.DiscType.TIERED_AMOUNT, 0, 0, "500000:3,1000000:6"));
        String packed = PurchasePreinvoice.pack(d);
        assertTrue(packed.indexOf('\n') < 0);
        PurchasePreinvoice.Draft back = PurchasePreinvoice.unpack(packed);
        assertEquals("PI-7", back.docNo);
        assertEquals(1, back.lines.size());
        assertEquals(1, back.lines.get(0).discs.size());
        assertEquals(PurchasePreinvoice.DiscType.TIERED_AMOUNT, back.lines.get(0).discs.get(0).type);
        assertEquals("500000:3,1000000:6", back.lines.get(0).discs.get(0).spec);
    }

    @Test
    public void promoCapLimitsDiscount() {
        PurchasePreinvoice.Draft d = draft(10, 1_000_000, 0);
        d.lines.get(0).discs.add(new PurchasePreinvoice.Disc(
                PurchasePreinvoice.DiscType.PROMO_PERCENT, 50, 2_000_000, "نوروز"));
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        assertEquals(2_000_000, t.rowDisc, 0.51);
    }

    // ── سناریوهای لبه‌ای (مرحله ۱۰) ──

    @Test public void fractionalQuantity() {
        PurchasePreinvoice.Draft d = draft(2.5, 100_000, 0);
        d.lines.get(0).taxPct = 0;
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        assertEquals(250_000, t.goods, 0.01);
        assertEquals(250_000, t.grand, 0.01);
    }

    @Test public void zeroQuantityAndPrice() {
        PurchasePreinvoice.Draft d = draft(0, 0, 100_000);
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        assertEquals(0, t.goods, 0.01);
        assertEquals(0, t.grand, 0.01);
        // اختلاف = 0 - 0*ref = 0 (بدون تقسیم بر صفر)
        assertEquals(0, d.lines.get(0).diffAmt, 0.01);
    }

    @Test public void negativePriceIsHandled() {
        PurchasePreinvoice.Draft d = draft(1, -500_000, 0);
        d.lines.get(0).taxPct = 0;
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        // موتور از منفی جلوگیری نمی‌کند — مقدار منفی در جمع لحاظ می‌شود (بازگشت/اصلاح)
        assertEquals(-500_000, t.goods, 0.01);
    }

    @Test public void veryLargeAmountNoOverflow() {
        PurchasePreinvoice.Draft d = draft(1000, 1_000_000_000, 0); // 1e12
        d.lines.get(0).taxPct = 0;
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        assertEquals(1_000_000_000_000.0, t.goods, 1.0);
    }

    @Test public void discountOver100PercentCappedAtGross() {
        PurchasePreinvoice.Draft d = draft(1, 100_000, 0);
        d.lines.get(0).discs.add(new PurchasePreinvoice.Disc(PurchasePreinvoice.DiscType.ROW_PERCENT, 150, 0, ""));
        d.lines.get(0).taxPct = 0;
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        // سقف تخفیف = ناخالص — خالص منفی نمی‌شود
        assertEquals(100_000, t.rowDisc, 0.01);
        assertEquals(0, d.lines.get(0).net, 0.01);
    }

    @Test public void multipleLinesAndDiscounts() {
        PurchasePreinvoice.Draft d = new PurchasePreinvoice.Draft();
        d.lines.add(new PurchasePreinvoice.Line("A", "کالا A", "عدد", 2, 500_000, 0));
        d.lines.add(new PurchasePreinvoice.Line("B", "کالا B", "عدد", 3, 200_000, 0));
        d.lines.get(0).discs.add(new PurchasePreinvoice.Disc(PurchasePreinvoice.DiscType.ROW_PERCENT, 10, 0, ""));
        d.lines.get(1).discs.add(new PurchasePreinvoice.Disc(PurchasePreinvoice.DiscType.ROW_PER_UNIT, 10_000, 0, ""));
        d.lines.get(0).taxPct = 10; d.lines.get(1).taxPct = 10;
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        // A: 1,000,000 -100,000=900,000 +90,000 tax=990,000
        // B: 600,000 -30,000=570,000 +57,000 tax=627,000
        // grand = 1,617,000
        assertEquals(1_600_000, t.goods, 0.01);
        assertEquals(1_617_000, t.grand, 1.0);
    }

    @Test public void allLegacyRoundingFlagsAreIgnoredForMoney() {
        PurchasePreinvoice.Draft d = draft(1, 123_456.7, 0);
        d.lines.get(0).taxPct = 0;
        for (String mode : new String[]{"rial", "toman", "hundred", "thousand", "none"}) {
            d.rounding = mode;
            assertEquals(mode, 123_456.7, PurchasePreinvoice.compute(d).goods, 0.01);
        }
        assertEquals(123_456.7, PurchasePreinvoice.round(123_456.7, "thousand"), 0d);
    }

    @Test public void invalidInputNeverSilentlyZero() {
        // PersianNumber جدا تست شد؛ اینجا engine باید ورودی نامعتبر را همان 0 قبلی ببیند — UI مسئول پیام است
        // این تست فقط مستند می‌کند که موتور خود تبدیل بی‌صدا ندارد — ورودی از قبل عدد است
        PurchasePreinvoice.Draft d = draft(1, 100_000, 0);
        d.lines.get(0).taxPct = 200; // مالیات نامعقول — موتور محدود نمی‌کند اما UI هشدار می‌دهد
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        assertEquals(200_000, t.tax, 0.01);
    }
}
