package ir.meelano.salesmanager;

import java.nio.charset.StandardCharsets;

/** Fixed-label CSV for a validated prefactor summary; no untrusted strings are exported. */
final class SummaryCsv {
    private SummaryCsv() { }
    static byte[] encode(ManagerSummaryRepository.Summary s) {
        if (s == null || s.totalCount < 0 || s.amountCount < 0 || s.amountCount > s.totalCount
                || (s.amountCount == 0 && s.sum != null) || (s.amountCount > 0 && s.sum == null))
            throw new IllegalArgumentException("Invalid summary");
        String text = "\uFEFFعنوان,مقدار\r\n"
                + "نوع گزارش,پیش‌فاکتورهای ذخیره‌شده؛ فروش قطعی نیست\r\n"
                + "محدوده,همه تاریخ‌ها و همه وضعیت‌ها شامل پیش‌نویس\r\n"
                + "تعداد کل," + s.totalCount + "\r\n"
                + "تعداد مبالغ مشخص," + s.amountCount + "\r\n"
                + "جمع مبالغ مشخص," + (s.sum == null ? "" : s.sum.toPlainString()) + "\r\n"
                + "واحد مبلغ,طبق دیتابیس؛ تأیید نشده\r\n";
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
