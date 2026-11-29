package ir.meelano.windowsinvoice;

import ir.meelano.windowsinvoice.InvoiceModels.InvoiceDraft;
import ir.meelano.windowsinvoice.InvoiceModels.InvoiceLine;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Explicitly incomplete handoff of the unsaved invoice draft; never an official tax payload. */
final class TaxDraftExport {
    static final String NOTICE = "پیش‌نویس دستی؛ ثبت یا ارسال نشده و برای بارگذاری در سامانه مودیان آماده نیست.";
    static final String MISSING = "شناسه مالیاتی فروشنده و خریدار، شماره منحصر به فرد مالیاتی، نوع و الگوی صورتحساب، شناسه معتبر کالا/خدمت و سایر اقلام الزامی از این پیش‌نویس قابل تأیید نیستند؛ طبق قرارداد واسط و دستورالعمل روز بررسی و تکمیل شوند.";
    private TaxDraftExport() { }

    static List<List<String>> rows(InvoiceDraft draft, boolean demo) {
        if (draft == null || draft.lines().isEmpty() || !PersianDate.isValidJalaliDate(draft.jalaliDate()))
            throw new IllegalArgumentException("مشتری، تاریخ معتبر و حداقل یک ردیف کالا لازم است.");
        InvoiceMath.Totals totals = InvoiceMath.calculate(draft.lines(), draft.globalDiscount(), draft.freight());
        if (draft.globalDiscount().signum() < 0 || draft.freight().signum() < 0
                || draft.globalDiscount().compareTo(totals.linesGross().subtract(totals.lineDiscounts())) > 0)
            throw new IllegalArgumentException("تخفیف یا باربری معتبر نیست.");
        List<List<String>> rows = new ArrayList<>();
        rows.add(List.of("هشدار", NOTICE));
        rows.add(List.of("محدودیت", MISSING));
        rows.add(List.of("منبع", demo ? "پیش‌نمایش آزمایشی؛ داده نمونه" : "پیش‌نویس جاری؛ ثبت‌نشده"));
        rows.add(List.of("تاریخ شمسی", draft.jalaliDate(), "نام مشتری", draft.customer().name(), "کد داخلی مشتری", Long.toString(draft.customer().code())));
        rows.add(List.of("یادداشت", draft.notes(), "روز تسویه", Integer.toString(draft.settlementDays()), "کد انبار داخلی", Integer.toString(draft.warehouseId())));
        rows.add(List.of("جمع ناخالص", totals.linesGross().toPlainString(), "تخفیف ردیف‌ها", totals.lineDiscounts().toPlainString(), "مالیات محاسبه‌شده برنامه", totals.tax().toPlainString()));
        rows.add(List.of("تخفیف کل", totals.globalDiscount().toPlainString(), "باربری", totals.freight().toPlainString(), "جمع نهایی برنامه", totals.payable().toPlainString()));
        rows.add(List.of("واحد پول", "واحد پول آتیران؛ تطبیق و تبدیل با مسئول مالی است"));
        rows.add(List.of("ردیف", "کد داخلی کالا", "شرح کالا", "بارکد داخلی (شناسه مالیاتی نیست)", "واحد", "مقدار", "نرخ واحد", "مبلغ ناخالص", "درصد تخفیف", "مبلغ تخفیف", "درصد مالیات", "مالیات محاسبه‌شده برنامه", "جمع ردیف قبل تخفیف کل/باربری", "شناسه مالیاتی کالا/خدمت (تکمیل نشده)"));
        int i = 1;
        for (InvoiceLine line : draft.lines()) {
            if (line.quantity().signum() <= 0 || line.discountPercent().signum() < 0 || line.discountPercent().compareTo(java.math.BigDecimal.valueOf(100)) > 0
                    || line.taxPercent().signum() < 0 || line.taxPercent().compareTo(java.math.BigDecimal.valueOf(100)) > 0)
                throw new IllegalArgumentException("مقدار یا درصدهای ردیف معتبر نیست.");
            rows.add(List.of(Integer.toString(i++), Long.toString(line.product().code()), line.product().name(), line.product().barcode(),
                    line.product().unit(), line.quantity().toPlainString(), line.product().unitPrice().toPlainString(), InvoiceMath.gross(line).toPlainString(),
                    line.discountPercent().toPlainString(), InvoiceMath.lineDiscount(line).toPlainString(), line.taxPercent().toPlainString(),
                    InvoiceMath.lineTax(line).toPlainString(), InvoiceMath.linePayable(line).toPlainString(), ""));
        }
        return rows;
    }

    static void writeXlsx(Path target, List<List<String>> rows) throws IOException {
        Path absolute = target.toAbsolutePath();
        Path temp = Files.createTempFile(absolute.getParent(), "meelano-export-", ".tmp");
        try {
            writeWorkbook(temp, rows);
            try { Files.move(temp, absolute, java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
            catch (java.nio.file.AtomicMoveNotSupportedException e) { Files.move(temp, absolute, java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temp); }
    }
    private static void writeWorkbook(Path target, List<List<String>> rows) throws IOException {
        try (OutputStream out = Files.newOutputStream(target); ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            put(zip, "[Content_Types].xml", """
                <?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""");
            put(zip, "_rels/.rels", """
                <?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""");
            put(zip, "xl/workbook.xml", """
                <?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="پیش نویس" sheetId="1" r:id="rId1"/></sheets></workbook>""");
            put(zip, "xl/_rels/workbook.xml.rels", """
                <?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""");
            StringBuilder sheet = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetViews><sheetView rightToLeft=\"1\" workbookViewId=\"0\"/></sheetViews><sheetFormatPr defaultColWidth=\"24\"/><sheetData>");
            for (int r = 0; r < rows.size(); r++) {
                sheet.append("<row r=\"").append(r + 1).append("\">");
                List<String> values = rows.get(r);
                for (int c = 0; c < values.size(); c++) {
                    sheet.append("<c r=\"").append((char)('A' + c)).append(r + 1).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                            .append(xml(values.get(c))).append("</t></is></c>");
                }
                sheet.append("</row>");
            }
            sheet.append("</sheetData></worksheet>");
            put(zip, "xl/worksheets/sheet1.xml", sheet.toString());
        }
    }
    private static String xml(String text) {
        StringBuilder out = new StringBuilder();
        text.codePoints().filter(c -> c == 9 || c == 10 || c == 13 || (c >= 32 && c <= 0xd7ff) || (c >= 0xe000 && c <= 0xfffd) || (c >= 0x10000 && c <= 0x10ffff)).forEach(c -> {
            switch (c) { case '&' -> out.append("&amp;"); case '<' -> out.append("&lt;"); case '>' -> out.append("&gt;"); case '"' -> out.append("&quot;"); default -> out.appendCodePoint(c); }
        });
        return out.toString();
    }
    private static void put(ZipOutputStream zip, String name, String value) throws IOException {
        zip.putNextEntry(new ZipEntry(name)); zip.write(value.getBytes(StandardCharsets.UTF_8)); zip.closeEntry();
    }
}
