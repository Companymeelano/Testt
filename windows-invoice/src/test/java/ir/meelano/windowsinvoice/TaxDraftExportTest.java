package ir.meelano.windowsinvoice;

import ir.meelano.windowsinvoice.InvoiceModels.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipFile;
import static org.junit.jupiter.api.Assertions.*;

class TaxDraftExportTest {
    @TempDir Path dir;
    @Test void exportsDraftWithoutTreatingBarcodeAsTaxIdOrFormula() throws Exception {
        Customer customer = new Customer(1, "=نام & مشتری", "", BigDecimal.ZERO);
        Product product = new Product(7, "کالا <آزمایشی>", "1234567890123", "عدد", new BigDecimal("100"), 1, "", 1);
        InvoiceLine line = new InvoiceLine(product, new BigDecimal("2"), new BigDecimal("10"), new BigDecimal("10"));
        InvoiceDraft draft = new InvoiceDraft(customer, List.of(line), "1405/09/08", "یادداشت", BigDecimal.TEN, BigDecimal.ZERO, 0, 0, "private-id");
        var rows = TaxDraftExport.rows(draft, true);
        assertEquals("آزمایشی", rows.get(2).get(1).contains("آزمایشی") ? "آزمایشی" : "");
        assertEquals("", rows.get(9).get(13));
        assertEquals("198", rows.get(9).get(12));
        assertEquals("188", rows.get(6).get(5));
        Path file = dir.resolve("draft.xlsx"); TaxDraftExport.writeXlsx(file, rows);
        try (ZipFile zip = new ZipFile(file.toFile())) {
            String xml = new String(zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml")).readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(xml.contains("t=\"inlineStr\""));
            assertTrue(xml.contains("=نام &amp; مشتری"));
            assertTrue(xml.contains("کالا &lt;آزمایشی&gt;"));
            assertFalse(xml.contains("<f>"));
            assertFalse(xml.contains("private-id"));
            assertTrue(xml.contains("ثبت یا ارسال نشده"));
        }
    }
    @Test void rejectsMissingAndInvalidDraft() {
        assertThrows(IllegalArgumentException.class, () -> TaxDraftExport.rows(null, false));
        Customer c = new Customer(1, "x", "", BigDecimal.ZERO);
        assertThrows(IllegalArgumentException.class, () -> TaxDraftExport.rows(new InvoiceDraft(c, List.of(), "1405/09/08", "", BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, ""), false));
    }
}
