package ir.meelano.manager.core;

import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

import ir.meelano.manager.data.Row;

/**
 * خروجی‌های حرفه‌ای پیش‌فاکتور خرید: ستون‌های گزارش (PDF/تصویر)، CSV با BOM،
 * اکسل (SpreadsheetML که Excel مستقیم باز می‌کند)، ورد (HTML با پسوند doc) و متن خلاصه.
 * همهٔ اعداد با ارقام فارسی و جداکنندهٔ هزارگان در متن‌ها، و خام در فایل‌های داده.
 */
public final class PreinvoiceExport {

    private PreinvoiceExport() { }

    /** Preserve every exact decimal digit in exported monetary values and quantities. */
    private static String decimal(BigDecimal value) {
        return value == null ? "0" : value.stripTrailingZeros().toPlainString();
    }

    private static String decimal(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return String.valueOf(value);
        return decimal(BigDecimal.valueOf(value));
    }

    /** Excel retains at most 15 significant numeric digits; longer exact values must be text. */
    private static String xlsNumberCell(BigDecimal value) {
        BigDecimal exactValue = value == null ? BigDecimal.ZERO : value.stripTrailingZeros();
        String type = exactValue.precision() > 15 ? "String" : "Number";
        return "<Cell><Data ss:Type=\"" + type + "\">"
                + exactValue.toPlainString() + "</Data></Cell>";
    }

    private static String xlsNumberCell(double value) {
        if (!Double.isFinite(value))
            return "<Cell><Data ss:Type=\"String\">" + String.valueOf(value) + "</Data></Cell>";
        return xlsNumberCell(BigDecimal.valueOf(value));
    }

    /** Format the stored timestamp as the corresponding local Jalali calendar date. */
    public static String dateText(long timestamp) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(timestamp);
        int day = Jalali.gregorianDay(c.get(java.util.Calendar.YEAR),
                c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH));
        return Jalali.dispFa(Jalali.format(day));
    }

    public static ReportCatalog.Col[] cols() {
        return new ReportCatalog.Col[]{
                new ReportCatalog.Col("code", "کد کالا", ReportCatalog.T_TEXT),
                new ReportCatalog.Col("name", "نام کالا", ReportCatalog.T_TEXT),
                new ReportCatalog.Col("unit", "واحد", ReportCatalog.T_TEXT),
                new ReportCatalog.Col("qty", "تعداد", ReportCatalog.T_NUM),
                new ReportCatalog.Col("price", "قیمت واحد (ریال)", ReportCatalog.T_MONEY),
                new ReportCatalog.Col("disc", "تخفیف ردیف (ریال)", ReportCatalog.T_MONEY),
                new ReportCatalog.Col("tax", "مالیات و عوارض (ریال)", ReportCatalog.T_MONEY),
                new ReportCatalog.Col("total", "جمع قلم (ریال)", ReportCatalog.T_MONEY),
                new ReportCatalog.Col("diff", "اختلاف با مرجع (ریال)", ReportCatalog.T_MONEY)};
    }

    public static List<Row> rows(PurchasePreinvoice.Draft d) {
        List<Row> out = new ArrayList<>();
        for (PurchasePreinvoice.Line l : d.lines) {
            Row r = new Row();
            r.put("code", l.code);
            r.put("name", l.name);
            r.put("unit", l.unit);
            r.put("qty", l.quantityValue());
            r.put("price", l.priceValue());
            r.put("disc", l.rowDiscountValue().add(l.invoiceDiscountValue()));
            r.put("tax", l.taxAmountValue().add(l.dutyAmountValue()));
            r.put("total", l.totalValue());
            r.put("diff", l.differenceValue());
            out.add(r);
        }
        return out;
    }

    public static String subtitle(PurchasePreinvoice.Draft d, PurchasePreinvoice.Totals t) {
        return "سند " + (d.docNo.isEmpty() ? "—" : d.docNo) + " • " + dateText(d.dateTs)
                + " • فروشنده: " + (d.supplierName.isEmpty() ? "—" : d.supplierName)
                + " • جمع کل " + Money.number(t.grandValue())
                + " • قابل پرداخت " + Money.number(t.payableValue()) + " ریال"
                + " • تخفیفات " + Money.number(t.discountPercentValue()) + "٪";
    }

    public static String summaryText(PurchasePreinvoice.Draft d, PurchasePreinvoice.Totals t) {
        StringBuilder sb = new StringBuilder();
        sb.append("پیش‌فاکتور خرید ").append(d.docNo).append('\n');
        sb.append("فروشنده: ").append(d.supplierName).append(" کد ").append(d.supplierCode).append('\n');
        sb.append("خریدار: ").append(d.buyerName).append(" کد ").append(d.buyerCode).append('\n');
        sb.append("تاریخ: ").append(dateText(d.dateTs))
          .append(" • سررسید: ").append(d.dueDays).append(" روز\n");
        for (PurchasePreinvoice.Line l : d.lines) {
            sb.append("• ").append(l.name).append(" — ").append(Money.number(l.quantityValue()))
              .append(' ').append(l.unit).append(" × ").append(Money.number(l.priceValue()))
              .append(" = ").append(Money.number(l.totalValue())).append(" ریال");
            if (l.differenceValue().signum() != 0)
                sb.append(" (اختلاف ").append(Money.number(l.differenceValue()))
                    .append(' ').append(Money.number(l.differencePercentValue())).append("٪)");
            sb.append('\n');
        }
        sb.append("جمع اقلام: ").append(Money.number(t.goodsValue())).append(" ریال\n");
        sb.append("تخفیفات: ").append(Money.number(t.discountSumValue())).append(" ریال (")
          .append(Money.number(t.discountPercentValue())).append("٪)\n");
        sb.append("مالیات: ").append(Money.number(t.taxValue())).append(" • عوارض: ")
          .append(Money.number(t.dutyValue())).append(" ریال\n");
        sb.append("قابل پرداخت: ").append(Money.number(t.payableValue())).append(" ریال");
        return sb.toString();
    }

    public static byte[] csv(PurchasePreinvoice.Draft d, PurchasePreinvoice.Totals t) {
        StringBuilder sb = new StringBuilder();
        sb.append("کد کالا;نام کالا;واحد;تعداد;قیمت واحد;تخفیف ردیف;تخفیف کل;مالیات;عوارض;جمع قلم;اختلاف با مرجع\n");
        for (PurchasePreinvoice.Line l : d.lines) {
            sb.append(l.code).append(';').append(l.name).append(';').append(l.unit).append(';')
              .append(decimal(l.quantityValue())).append(';').append(decimal(l.priceValue())).append(';')
              .append(decimal(l.rowDiscountValue())).append(';').append(decimal(l.invoiceDiscountValue())).append(';')
              .append(decimal(l.taxAmountValue())).append(';').append(decimal(l.dutyAmountValue())).append(';')
              .append(decimal(l.totalValue())).append(';').append(decimal(l.differenceValue())).append('\n');
        }
        sb.append(";;;;;;;;جمع کل;").append(decimal(t.grandValue())).append('\n');
        sb.append(";;;;;;;;قابل پرداخت;").append(decimal(t.payableValue())).append('\n');
        byte[] body = sb.toString().getBytes(Charset.forName("UTF-8"));
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] out = new byte[bom.length + body.length];
        System.arraycopy(bom, 0, out, 0, bom.length);
        System.arraycopy(body, 0, out, bom.length, body.length);
        return out;
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String tableHtml(PurchasePreinvoice.Draft d, PurchasePreinvoice.Totals t) {
        StringBuilder sb = new StringBuilder();
        sb.append("<table border='1' cellspacing='0' cellpadding='4' style='border-collapse:collapse;font-family:Tahoma;'>");
        sb.append("<tr><th>کد کالا</th><th>نام کالا</th><th>واحد</th><th>تعداد</th><th>قیمت واحد</th>")
          .append("<th>تخفیف ردیف</th><th>تخفیف کل</th><th>مالیات</th><th>عوارض</th><th>جمع قلم</th><th>اختلاف</th></tr>");
        for (PurchasePreinvoice.Line l : d.lines) {
            sb.append("<tr><td>").append(esc(l.code)).append("</td><td>").append(esc(l.name))
              .append("</td><td>").append(esc(l.unit)).append("</td><td>").append(decimal(l.quantityValue()))
              .append("</td><td>").append(decimal(l.priceValue())).append("</td><td>").append(decimal(l.rowDiscountValue()))
              .append("</td><td>").append(decimal(l.invoiceDiscountValue())).append("</td><td>").append(decimal(l.taxAmountValue()))
              .append("</td><td>").append(decimal(l.dutyAmountValue())).append("</td><td>").append(decimal(l.totalValue()))
              .append("</td><td>").append(decimal(l.differenceValue())).append("</td></tr>");
        }
        sb.append("<tr><td colspan='9'>جمع کل</td><td colspan='2'>").append(decimal(t.grandValue())).append("</td></tr>");
        sb.append("<tr><td colspan='9'>قابل پرداخت پس از تخفیف نقدی</td><td colspan='2'>")
          .append(decimal(t.payableValue())).append("</td></tr></table>");
        return sb.toString();
    }

    public static byte[] doc(PurchasePreinvoice.Draft d, PurchasePreinvoice.Totals t) {
        String html = "<html dir='rtl'><head><meta charset='utf-8'><title>پیش‌فاکتور خرید "
                + esc(d.docNo) + "</title></head><body><h2>پیش‌فاکتور خرید " + esc(d.docNo) + "</h2>"
                + "<p>فروشنده: " + esc(d.supplierName) + " • کد ملی: " + esc(d.supplierNatId)
                + " • تلفن: " + esc(d.supplierPhone) + "<br>نشانی: " + esc(d.supplierAddress) + "</p>"
                + "<p>خریدار: " + esc(d.buyerName) + " • کد: " + esc(d.buyerCode)
                + " • تاریخ: " + dateText(d.dateTs)
                + " • سررسید: " + d.dueDays + " روز • یادداشت: " + esc(d.note) + "</p>"
                + tableHtml(d, t) + "</body></html>";
        return html.getBytes(Charset.forName("UTF-8"));
    }

    public static byte[] xls(PurchasePreinvoice.Draft d, PurchasePreinvoice.Totals t) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
          .append("<?mso-application progid=\"Excel.Sheet\"?>\n")
          .append("<Workbook xmlns=\"urn:schemas-microsoft-com:office:spreadsheet\" ")
          .append("xmlns:ss=\"urn:schemas-microsoft-com:office:spreadsheet\">\n")
          .append("<Worksheet ss:Name=\"پیش فاکتور خرید\"><Table>\n");
        sb.append("<Row><Cell><Data ss:Type=\"String\">پیش‌فاکتور خرید ").append(esc(d.docNo))
          .append("</Data></Cell></Row>\n");
        sb.append("<Row><Cell><Data ss:Type=\"String\">فروشنده: ").append(esc(d.supplierName))
          .append(" • خریدار: ").append(esc(d.buyerName))
          .append(" • تاریخ: ").append(dateText(d.dateTs))
          .append("</Data></Cell></Row>\n");
        String[] head = {"کد کالا", "نام کالا", "واحد", "تعداد", "قیمت واحد", "تخفیف ردیف",
                "تخفیف کل", "مالیات", "عوارض", "جمع قلم", "اختلاف"};
        sb.append("<Row>");
        for (String h : head) sb.append("<Cell><Data ss:Type=\"String\">").append(h).append("</Data></Cell>");
        sb.append("</Row>\n");
        for (PurchasePreinvoice.Line l : d.lines) {
            sb.append("<Row>")
              .append("<Cell><Data ss:Type=\"String\">").append(esc(l.code)).append("</Data></Cell>")
              .append("<Cell><Data ss:Type=\"String\">").append(esc(l.name)).append("</Data></Cell>")
              .append("<Cell><Data ss:Type=\"String\">").append(esc(l.unit)).append("</Data></Cell>")
              .append(xlsNumberCell(l.quantityValue()))
              .append(xlsNumberCell(l.priceValue()))
              .append(xlsNumberCell(l.rowDiscountValue()))
              .append(xlsNumberCell(l.invoiceDiscountValue()))
              .append(xlsNumberCell(l.taxAmountValue()))
              .append(xlsNumberCell(l.dutyAmountValue()))
              .append(xlsNumberCell(l.totalValue()))
              .append(xlsNumberCell(l.differenceValue()))
              .append("</Row>\n");
        }
        sb.append("<Row><Cell><Data ss:Type=\"String\">جمع کل</Data></Cell>")
          .append(xlsNumberCell(t.grandValue())).append("</Row>\n");
        sb.append("<Row><Cell><Data ss:Type=\"String\">قابل پرداخت</Data></Cell>")
          .append(xlsNumberCell(t.payableValue())).append("</Row>\n");
        sb.append("</Table></Worksheet></Workbook>\n");
        return sb.toString().getBytes(Charset.forName("UTF-8"));
    }
}
