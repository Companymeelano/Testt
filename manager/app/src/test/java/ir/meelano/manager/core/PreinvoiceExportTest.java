package ir.meelano.manager.core;

import org.junit.Test;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PreinvoiceExportTest {
    @Test public void fractionalQuantitiesArePreservedInExports() {
        PurchasePreinvoice.Draft d = new PurchasePreinvoice.Draft();
        d.lines.add(new PurchasePreinvoice.Line("1001", "کالا", "کیلوگرم", 2.5, 100, 0));
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        assertTrue(PreinvoiceExport.summaryText(d, t).contains("۲٫۵"));
        assertTrue(new String(PreinvoiceExport.csv(d, t), StandardCharsets.UTF_8).contains(";2.5;"));
        assertTrue(new String(PreinvoiceExport.doc(d, t), StandardCharsets.UTF_8).contains(">2.5<"));
        assertTrue(new String(PreinvoiceExport.xls(d, t), StandardCharsets.UTF_8).contains(">2.5<"));
    }

    @Test public void fractionalRialAmountsSurviveEveryPreinvoiceExport() {
        PurchasePreinvoice.Draft d = new PurchasePreinvoice.Draft();
        PurchasePreinvoice.Line line = new PurchasePreinvoice.Line("1002", "قلم دقیق", "عدد", 0.5, 1.01, 0);
        line.taxPct = 0;
        d.lines.add(line);
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        assertEquals(0.505, t.payable, 0.0000000001);
        assertTrue(PreinvoiceExport.summaryText(d, t).contains("۰٫۵۰۵"));
        assertTrue(new String(PreinvoiceExport.csv(d, t), StandardCharsets.UTF_8).contains(";0.505;"));
        assertTrue(new String(PreinvoiceExport.doc(d, t), StandardCharsets.UTF_8).contains(">0.505<"));
        assertTrue(new String(PreinvoiceExport.xls(d, t), StandardCharsets.UTF_8).contains(">0.505<"));
    }

    @Test public void spreadsheetStoresBeyondFifteenSignificantDigitsAsText() {
        PurchasePreinvoice.Draft d = new PurchasePreinvoice.Draft();
        PurchasePreinvoice.Line line = new PurchasePreinvoice.Line(
                "1003", "مبلغ دقیق بزرگ", "عدد", 1, 123456789012345.67, 0);
        line.taxPct = 0;
        d.lines.add(line);
        PurchasePreinvoice.Totals t = PurchasePreinvoice.compute(d);
        String xls = new String(PreinvoiceExport.xls(d, t), StandardCharsets.UTF_8);
        assertTrue(xls.contains("<Data ss:Type=\"String\">123456789012345.67</Data>"));
    }

    @Test public void arbitraryPrecisionInputSurvivesCalculationStorageAndSpreadsheetExport() {
        PurchasePreinvoice.Draft draft = new PurchasePreinvoice.Draft();
        BigDecimal quantity = new BigDecimal("1.2345");
        BigDecimal price = new BigDecimal("123456789012345.6789");
        PurchasePreinvoice.Line line = new PurchasePreinvoice.Line(
                "1004", "مبلغ با دقت بالا", "عدد", quantity, price, BigDecimal.ZERO);
        line.setTaxPercent(BigDecimal.ZERO);
        draft.lines.add(line);

        PurchasePreinvoice.Totals totals = PurchasePreinvoice.compute(draft);
        BigDecimal expected = quantity.multiply(price);
        assertEquals(expected.stripTrailingZeros(), totals.goodsValue().stripTrailingZeros());
        assertEquals(expected.stripTrailingZeros(), totals.payableValue().stripTrailingZeros());
        PurchasePreinvoice.Draft restored = PurchasePreinvoice.unpack(PurchasePreinvoice.pack(draft));
        assertEquals(quantity, restored.lines.get(0).quantityValue());
        assertEquals(price, restored.lines.get(0).priceValue());

        String xls = new String(PreinvoiceExport.xls(restored, PurchasePreinvoice.compute(restored)),
                StandardCharsets.UTF_8);
        assertTrue(xls.contains("<Data ss:Type=\"String\">123456789012345.6789</Data>"));
        assertTrue(xls.contains("<Data ss:Type=\"String\">" + expected.toPlainString() + "</Data>"));
        assertTrue(new String(PreinvoiceExport.csv(restored, PurchasePreinvoice.compute(restored)),
                StandardCharsets.UTF_8).contains(expected.toPlainString()));
    }

    @Test public void timestampIsConvertedToItsLocalJalaliDate() {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(2024, Calendar.MARCH, 20, 12, 0, 0);
        String expected = Jalali.dispFa(Jalali.format(Jalali.gregorianDay(2024, 3, 20)));
        assertEquals(expected, PreinvoiceExport.dateText(c.getTimeInMillis()));
    }
}
