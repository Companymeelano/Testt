package ir.meelano.android;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Safe, read-only diagnostic catalogue and shareable report formatter. */
final class MeelanoDiagnostics {
    static final String PASS = "PASS";
    static final String FAIL = "FAIL";
    static final String WARN = "WARN";
    static final String SKIP = "SKIP";

    private MeelanoDiagnostics() { }

    static final class TableCheck {
        final String section;
        final String table;
        final boolean optional;

        TableCheck(String section, String table, boolean optional) {
            this.section = section;
            this.table = table;
            this.optional = optional;
        }

        String id() { return "sql.object." + table.toLowerCase(Locale.US); }
        String title() { return "dbo." + table; }
        String statement() { return "SELECT TOP (0) * FROM dbo.[" + table + "]"; }
    }

    static final class Result {
        final String id;
        final String section;
        final String title;
        final String status;
        final long elapsedMs;
        final String detail;

        Result(String id, String section, String title, String status, long elapsedMs, String detail) {
            this.id = safeText(id);
            this.section = safeText(section);
            this.title = safeText(title);
            this.status = normalizeStatus(status);
            this.elapsedMs = Math.max(0L, elapsedMs);
            this.detail = safeText(detail);
        }
    }

    static List<TableCheck> tableChecks() {
        List<TableCheck> checks = new ArrayList<>();
        add(checks, "فروش و گزارش‌ها", false, "sailfact", "subsailfact");
        add(checks, "پیش‌فاکتورهای آتیران", true, "sailfact_pish", "subsailfact_pish");
        add(checks, "مشتریان و مسیر دسترسی", false, "CUSTOMERS");
        add(checks, "مشتریان و مسیر دسترسی", true, "visitors", "vw_customer");
        add(checks, "کالا و موجودی", false, "inventory");
        add(checks, "کالا و موجودی", true, "kagroup", "anbars", "inventory_anbars", "ka_act", "ka_image", "Variety", "UNITS");
        add(checks, "چک و وصول", true, "getchk", "putchk", "CheckTypes");
        add(checks, "خرید", true, "buyfact", "subbuyfact");
        add(checks, "ویزیت و هدف‌گذاری", true, "Visit", "masir", "Quarter", "vis_goals", "MasirGoals");
        add(checks, "حساب و هویت آتیران", true, "sys_users", "sys_vis");
        add(checks, "پیش‌فاکتور و نتیجهٔ ویزیت", true,
                "meelano_prefactors", "meelano_prefactor_items", "meelano_prefactors_ready_for_invoice", "meelano_visit_results", "meelano_day_reports");
        add(checks, "پرسنل و حضور", true,
                "meelano_attendance", "meelano_leave_requests", "meelano_hr_staff", "meelano_hr_month",
                "meelano_hr_advance", "meelano_hr_holiday", "meelano_hr_mission", "meelano_hr_incomplete",
                "meelano_hr_shift", "meelano_hr_shift_day", "meelano_hr_zone", "meelano_hr_inbox");
        add(checks, "تحویل بار", true, "meelano_delivery", "meelano_delivery_item", "meelano_delivery_log", "meelano_staff_user");
        add(checks, "گفتگو و همکاری", true,
                "meelano_chat_members", "meelano_chat_messages", "meelano_chat_settings");
        add(checks, "دسترسی و درخواست مشتری", true,
                "meelano_access_roles", "meelano_access_users", "meelano_customer_requests");
        add(checks, "تحلیل مالی و مدیریتی", true,
                "cust_act", "baze", "overal_setting", "Sys_Mandeh_Customer", "VW_Forush_DarBazeZamani",
                "BANK", "BANK_NAME", "CITYS", "regions", "ActNames", "SaleFactTasvieh");
        return Collections.unmodifiableList(checks);
    }

    private static void add(List<TableCheck> into, String section, boolean optional, String... tables) {
        for (String table : tables) into.add(new TableCheck(section, table, optional));
    }

    static Result passed(String id, String section, String title, long elapsedMs, String detail) {
        return new Result(id, section, title, PASS, elapsedMs, detail);
    }

    static Result skipped(String id, String section, String title, String detail) {
        return new Result(id, section, title, SKIP, 0L, detail);
    }

    static Result failed(String id, String section, String title, String status,
                         long elapsedMs, Throwable error) {
        return new Result(id, section, title, status, elapsedMs, safeFailure(error));
    }

    /** Never copies exception text into a result; only type/state/code and a few allowlisted categories are emitted. */
    static String safeFailure(Throwable error) {
        if (error == null) return "تشخیص: خطای نامشخص";
        SQLException sql = findSqlException(error);
        String type = safeClassName(error.getClass().getSimpleName());
        StringBuilder out = new StringBuilder("نوع=").append(type);
        String diagnosis = diagnosis(error, sql);
        if (!diagnosis.isEmpty()) out.append("؛ تشخیص=").append(diagnosis);
        if (sql != null) {
            String state = sql.getSQLState();
            if (state != null && state.matches("[A-Za-z0-9]{5}")) out.append("؛ SQLState=").append(state);
            out.append("؛ کد=").append(sql.getErrorCode());
        }
        return out.toString();
    }

    private static SQLException findSqlException(Throwable error) {
        Throwable current = error;
        for (int i = 0; current != null && i < 8; i++, current = current.getCause()) {
            if (current instanceof SQLException) return (SQLException) current;
        }
        return null;
    }

    private static String diagnosis(Throwable error, SQLException sql) {
        Throwable current = error;
        for (int i = 0; current != null && i < 8; i++, current = current.getCause()) {
            if (current instanceof java.net.UnknownHostException) return "نام میزبان از DNS پیدا نشد";
            if (current instanceof java.net.SocketTimeoutException || current instanceof java.sql.SQLTimeoutException)
                return "مهلت پاسخ تمام شد";
            if (current instanceof java.net.NoRouteToHostException) return "مسیر شبکه در دسترس نیست";
            if (current instanceof java.net.ConnectException) return "اتصال TCP برقرار نشد یا رد شد";
            if (current instanceof java.net.SocketException) return "خطای سوکت یا مسیر TCP";
        }
        if (sql != null) {
            String state = sql.getSQLState();
            int code = sql.getErrorCode();
            if (code == 4060) return "دیتابیس انتخاب‌شده یا مجوز اتصال به دیتابیس";
            if (code == 18456) return "احراز هویت SQL";
            if (code == 208) return "جدول/نما پیدا نشد";
            if (code == 229) return "مجوز خواندن SQL";
            if (state != null) {
                if (state.startsWith("08")) return "ارتباط درایور و سرور SQL";
                if (state.startsWith("28") || code == 18456) return "احراز هویت SQL";
                if (state.startsWith("HYT") || state.startsWith("S1T")) return "مهلت پاسخ SQL تمام شد";
                if (state.startsWith("42") || code == 208 || code == 229)
                    return "شیء/ساختار داده یا مجوز خواندن";
            }
        }
        if (error instanceof MainActivity.DbException) {
            String category = safeDbExceptionCategory((MainActivity.DbException) error);
            return category.isEmpty() ? "پیکربندی یا اتصال SQL؛ پیام خام به‌دلیل حریم خصوصی حذف شد" : category;
        }
        return "خطا؛ متن خام به‌دلیل حریم خصوصی حذف شد";
    }

    /** Classifies a few application-owned messages without ever copying their text into the report. */
    private static String safeDbExceptionCategory(MainActivity.DbException error) {
        String message = error == null ? "" : error.getMessage();
        if (message == null) message = "";
        String lower = message.toLowerCase(Locale.ROOT);
        if (message.contains("پروفایل SQL ناقص") || message.contains("کلید امن رمز"))
            return "پروفایل اتصال ناقص یا کلید امن در دسترس نیست";
        if (message.contains("آدرس سرور نامعتبر") || message.contains("پورت باید"))
            return "تنظیم آدرس یا پورت اتصال نامعتبر است";
        if (message.contains("رمز عبور") || message.contains("نام کاربری") || lower.contains("login failed") || lower.contains("authentication"))
            return "احراز هویت یا مجوز ورود SQL";
        if (message.contains("دیتابیس انتخاب‌شده") || message.contains("پایگاه دادهٔ انتخاب‌شده") || lower.contains("cannot open database"))
            return "دیتابیس انتخاب‌شده یا مجوز اتصال به آن";
        if (message.contains("پیش‌نمایش طراحی")) return "حالت پیش‌نمایش است و اتصال SQL عمداً غیرفعال است";
        if (lower.contains("timed out") || lower.contains("timeout")) return "مهلت پاسخ شبکه/SQL تمام شد";
        if (lower.contains("connection refused") || lower.contains("reset")) return "اتصال TCP/SQL رد یا قطع شد";
        return "";
    }

    static String report(String generatedAt, String appVersion, int androidApi,
                         String edition, List<Result> results) {
        List<Result> safeResults = results == null ? Collections.<Result>emptyList() : results;
        int pass = 0, fail = 0, warn = 0, skip = 0;
        for (Result result : safeResults) {
            if (result == null) continue;
            if (PASS.equals(result.status)) pass++;
            else if (FAIL.equals(result.status)) fail++;
            else if (WARN.equals(result.status)) warn++;
            else skip++;
        }
        StringBuilder out = new StringBuilder(2048);
        out.append("گزارش عیب‌یابی فنی اتصال\n")
                .append("زمان: ").append(safeText(generatedAt)).append("\n")
                .append("نسخهٔ برنامه: ").append(safeText(appVersion)).append(" • Android API: ").append(Math.max(0, androidApi)).append(" • نسخه: ").append(safeText(edition)).append("\n")
                .append("جمع‌بندی: موفق=").append(pass).append("، ناموفق=").append(fail)
                .append("، هشدار=").append(warn).append("، اجرا‌نشده=").append(skip).append("\n\n")
                .append("حریم خصوصی و دامنه: این گزارش شامل نام میزبان/IP، نام دیتابیس، نام کاربر، رمز، توکن، شناسه‌های مالیاتی، متن خام خطا یا ردیف‌های داده نیست. بررسی‌های SQL فقط SELECT 1 و SELECT TOP (0) هستند و ردیف کسب‌وکار را نمی‌خوانند. آزمون شبکه فقط اتصال TCP است؛ هیچ فرمان دوربین/دزدگیر یا درخواست HTTP احراز هویت‌شده به سرویس‌های بیرونی اجرا نمی‌شود.\n")
                .append("یادداشت: بررسی شیء/مجوز، سلامت اتصال و مسیر شبکه است؛ منطق محاسبات هر صفحه یا اعتبار محتوای داده را اثبات نمی‌کند.\n\n")
                .append("نتایج تفکیک‌شده:\n");
        for (Result result : safeResults) {
            if (result == null) continue;
            out.append('[').append(result.status).append("] ")
                    .append(result.section).append(" | ").append(result.title)
                    .append(" | ").append(result.elapsedMs).append(" ms");
            if (!result.detail.isEmpty()) out.append(" | ").append(result.detail);
            out.append('\n');
        }
        return out.toString();
    }

    private static String normalizeStatus(String status) {
        if (PASS.equals(status) || FAIL.equals(status) || WARN.equals(status) || SKIP.equals(status)) return status;
        return WARN;
    }

    private static String safeText(String value) {
        if (value == null) return "";
        // The report only receives app-owned labels and fixed classifications. Strip line breaks so
        // unexpected configured text can never forge extra report records.
        return value.replace('\r', ' ').replace('\n', ' ').trim();
    }

    private static String safeClassName(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_$]{1,80}")) return "Exception";
        return name;
    }
}
