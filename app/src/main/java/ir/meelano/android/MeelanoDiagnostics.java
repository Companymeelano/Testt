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
        final String schema;
        final String table;
        final boolean optional;

        TableCheck(String section, String table, boolean optional) {
            this(section, "dbo", table, optional);
        }

        TableCheck(String section, String schema, String table, boolean optional) {
            this.section = section;
            this.schema = schema;
            this.table = table;
            this.optional = optional;
        }

        String id() { return "sql.object." + schema.toLowerCase(Locale.US) + "." + table.toLowerCase(Locale.US); }
        String title() { return schema + "." + table; }
        String statement() { return "SELECT TOP (0) * FROM [" + schema + "].[" + table + "]"; }
    }

    enum MissingObjectKind {
        APPLICATION_OWNED_LAZY,
        LEGACY_OR_OPTIONAL_ATIRAN,
        ATIRAN_FEATURE_DEPENDENCY,
        ATIRAN_SCHEMA_REQUIRED,
        DATABASE_ADMIN_REVIEW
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
        add(checks, "کالا و موجودی", true, "kagroup", "anbars", "inventory_anbars", "ka_act", "ka_image", "Variety", "UNITS", "Inventory_Anbars_Variety");
        addSchema(checks, "تولید و فرمول‌ها", "produce", true,
                "Production", "ProductionCost", "Formulation", "FormulationItems", "FormulationCost", "IndirectCost");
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

    private static void addSchema(List<TableCheck> into, String section, String schema,
                                  boolean optional, String... tables) {
        for (String table : tables) into.add(new TableCheck(section, schema, table, optional));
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

    static Result vpnRoutePolicy(boolean vpnDetected, boolean directRouteSelected, boolean sqlPathVerified) {
        if (!vpnDetected) return passed("network.sql.route-policy", "شبکه و سرور SQL", "سیاست مسیر VPN", 0L,
                "VPN فعال تشخیص داده نشد؛ مسیر پیش‌فرض دستگاه استفاده می‌شود.");
        if (sqlPathVerified) {
            return passed("network.sql.route-policy", "شبکه و سرور SQL", "سیاست مسیر VPN", 0L,
                    directRouteSelected
                            ? "VPN فعال بود؛ مسیر مستقیم انتخاب شد و دسترسی SQL تأیید شد."
                            : "VPN فعال است و مسیر مستقیم انتخاب نشد؛ بااین‌حال مسیر فعلی SQL با TCP یا نشست SQL تأیید شد.");
        }
        return new Result("network.sql.route-policy", "شبکه و سرور SQL", "سیاست مسیر VPN", WARN, 0L,
                directRouteSelected
                        ? "VPN فعال است؛ مسیر مستقیم انتخاب شد، اما دسترسی SQL هنوز تأیید نشده است."
                        : "VPN فعال است و مسیر مستقیم قابل انتخاب نبود؛ دسترسی SQL از مسیر فعلی تأیید نشد.");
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
            if (code == 208) return "شیء در schema مورد انتظار پیدا نشد؛ نام، schema یا دیتابیس را بررسی کنید";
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

    static boolean isMissingSqlObject(Throwable error) {
        SQLException sql = findSqlException(error);
        if (sql == null) return false;
        String state = sql.getSQLState();
        return sql.getErrorCode() == 208 || "42S02".equalsIgnoreCase(state) || "S0002".equalsIgnoreCase(state);
    }

    static boolean isSqlObjectPermissionError(Throwable error) {
        SQLException sql = findSqlException(error);
        return sql != null && sql.getErrorCode() == 229;
    }

    static MissingObjectKind missingObjectKind(String id) {
        String[] objectParts = objectParts(id);
        if (objectParts == null) return MissingObjectKind.DATABASE_ADMIN_REVIEW;
        String schema = objectParts[0], table = objectParts[1];
        if ("dbo".equals(schema) && isApplicationManagedTable(table)) return MissingObjectKind.APPLICATION_OWNED_LAZY;
        if ("produce".equals(schema) || ("dbo".equals(schema)
                && oneOf(table, "quarter", "variety", "masir", "regions", "citys", "sys_users")))
            return MissingObjectKind.ATIRAN_SCHEMA_REQUIRED;
        if ("dbo".equals(schema) && oneOf(table, "anbars", "inventory_anbars", "inventory_anbars_variety",
                "ka_act", "buyfact", "subbuyfact", "overal_setting"))
            return MissingObjectKind.ATIRAN_FEATURE_DEPENDENCY;
        if (isOptionalDiagnosticObject(id)) return MissingObjectKind.LEGACY_OR_OPTIONAL_ATIRAN;
        return MissingObjectKind.DATABASE_ADMIN_REVIEW;
    }

    private static boolean isOptionalDiagnosticObject(String id) {
        if (id == null) return false;
        String normalizedId = id.toLowerCase(Locale.US);
        for (TableCheck check : tableChecks())
            if (check.id().equals(normalizedId)) return check.optional;
        return false;
    }

    private static boolean isApplicationManagedTable(String table) {
        return table.startsWith("meelano_hr_")
                || oneOf(table, "meelano_access_roles", "meelano_access_users", "meelano_customer_requests",
                "meelano_visit_results", "meelano_day_reports", "meelano_delivery", "meelano_delivery_item",
                "meelano_delivery_log", "meelano_staff_user", "meelano_chat_members", "meelano_chat_messages",
                "meelano_chat_settings", "meelano_attendance", "meelano_leave_requests", "meelano_prefactors",
                "meelano_prefactor_items", "meelano_prefactors_ready_for_invoice");
    }

    private static String[] objectParts(String id) {
        if (id == null) return null;
        String normalizedId = id.toLowerCase(Locale.US);
        if (!normalizedId.startsWith("sql.object.")) return null;
        String object = normalizedId.substring("sql.object.".length());
        int separator = object.lastIndexOf('.');
        if (separator > 0) return new String[]{object.substring(0, separator), object.substring(separator + 1)};
        return new String[]{"dbo", object};
    }

    private static boolean oneOf(String value, String... choices) {
        for (String choice : choices) if (choice.equals(value)) return true;
        return false;
    }

    static String missingObjectCategoryLabel(String id) {
        switch (missingObjectKind(id)) {
            case APPLICATION_OWNED_LAZY:
                return "جدول/نمای اختصاصی MEELANO با آماده‌سازی تنبل در ماژول برنامه";
            case LEGACY_OR_OPTIONAL_ATIRAN:
                return "شیء اختیاری یا وابسته به ماژول/نسخهٔ آتیران";
            case ATIRAN_FEATURE_DEPENDENCY:
                return "وابستگی شرطی آتیران برای ماژول انبار/تولید؛ در صورت استفاده نیازمند بررسی مدیر پایگاه داده";
            case ATIRAN_SCHEMA_REQUIRED:
                return "وابستگی schema آتیران؛ نیازمند بررسی مدیر پایگاه داده";
            default:
                return "نام، schema یا مجوز نیازمند بررسی مدیر پایگاه داده";
        }
    }

    /** Actionable, non-sensitive guidance for a missing object; never includes configured server data. */
    static String objectMissingGuidance(String id) {
        String[] objectParts = objectParts(id);
        if (objectParts == null) return "";
        String schema = objectParts[0], table = objectParts[1];
        if ("dbo".equals(schema) && isApplicationManagedTable(table)) {
            if (table.startsWith("meelano_hr_") || "meelano_attendance".equals(table) || "meelano_leave_requests".equals(table))
                return "با ورود به بخش منابع انسانی/حضور آماده می‌شود؛ عیب‌یابی فقط‌خواندنی عمداً DDL یا دادهٔ اولیه اجرا نمی‌کند.";
            if ("meelano_access_roles".equals(table) || "meelano_access_users".equals(table))
                return "هنگام استفاده از صفحهٔ مدیریت دسترسی آماده می‌شود؛ عیب‌یابی آن را ایجاد نمی‌کند.";
            if ("meelano_customer_requests".equals(table))
                return "هنگام استفاده از گردش درخواست مشتری آماده می‌شود؛ عیب‌یابی آن را ایجاد نمی‌کند.";
            if ("meelano_visit_results".equals(table) || "meelano_day_reports".equals(table)
                    || "meelano_prefactors".equals(table) || "meelano_prefactor_items".equals(table)
                    || "meelano_prefactors_ready_for_invoice".equals(table))
                return "هنگام استفاده از گردش پیش‌فاکتور/ویزیت آماده می‌شود؛ عیب‌یابی آن را ایجاد نمی‌کند.";
            if (table.startsWith("meelano_chat_") || "meelano_delivery".equals(table)
                    || "meelano_delivery_item".equals(table) || "meelano_delivery_log".equals(table)
                    || "meelano_staff_user".equals(table))
                return "هنگام استفاده از ماژول گفتگو/تحویل آماده می‌شود؛ عیب‌یابی آن را ایجاد نمی‌کند.";
            return "ماژول MEELANO این ساختار را هنگام استفاده ایجاد می‌کند؛ عیب‌یابی آن را ایجاد نمی‌کند.";
        }
        if ("produce".equals(schema))
            return "ساختار تولید آتیران است، نه جدول قابل‌ساخت خودکار MEELANO؛ اگر تولید فعال است، نصب schema رسمی و مجوزها را با مدیر پایگاه داده بررسی کنید.";
        if ("quarter".equals(table))
            return "برای نگاشت مسیرها و محدودهٔ مشتری استفاده می‌شود؛ schema/نام واقعی این شیء را با مدیر پایگاه دادهٔ آتیران تطبیق دهید.";
        if ("variety".equals(table))
            return "برای تنوع کالا و ثبت امن موجودی/تولید لازم است؛ بدون schema رسمی آتیران، ماژول تولید باید بسته بماند و جدول مشابه حدسی ساخته نشود.";
        if (oneOf(table, "masir", "regions", "citys"))
            return "برای سلسله‌مراتب مسیر مشتری استفاده می‌شود؛ نام و schema رسمی آتیران و مجوز SELECT را با مدیر پایگاه داده بررسی کنید.";
        if ("sys_users".equals(table))
            return "برای اعتبارسنجی کاربر مدیر آتیران لازم است؛ وجود شیء و مجوز SELECT را با مدیر پایگاه داده بررسی کنید.";
        if ("checktypes".equals(table))
            return "برای نام‌گذاری نوع چک استفاده می‌شود؛ در نبود آن برنامه می‌تواند کد خام را نشان دهد؛ نصب/مجوز را فقط اگر گردش چک لازم است بررسی کنید.";
        if ("inventory_anbars_variety".equals(table))
            return "برای نمایش موجودی معمولی دفتر کا_act مسیر پشتیبان دارد؛ اما پیش‌پرواز ثبت تولید این شیء را لازم می‌داند. اگر تولید فعال است، مدیر پایگاه داده schema رسمی آتیران را بررسی کند.";
        if ("overal_setting".equals(table))
            return "برای تولید، برنامه وجود تنظیم آتیران با id=67 را لازم دارد؛ اگر تولید استفاده می‌شود، مدیر پایگاه داده جدول/ستون‌ها و مجوز SELECT را بررسی کند. مقدار تنظیم در عیب‌یابی خوانده نمی‌شود.";
        if (oneOf(table, "anbars", "inventory_anbars", "ka_act"))
            return "وابستگی موجودی/انبار آتیران است؛ در صورت استفاده از ماژول انبار/تولید، مدیر پایگاه داده schema رسمی و مجوزها را بررسی کند؛ ساختار حدسی ساخته نشود.";
        if ("buyfact".equals(table) || "subbuyfact".equals(table))
            return "دفتر خرید آتیران برای پیش‌پرواز تولید لازم است؛ اگر ثبت تولید فعال است، مدیر پایگاه داده نسخهٔ schema و مجوزها را بررسی کند.";
        if ("sys_vis".equals(table))
            return "نگاشت اختیاری هویت ویزیتور آتیران است؛ اگر تطبیق ویزیتور لازم است، ساختار واقعی و مجوز SELECT را بررسی کنید.";
        if ("getchk".equals(table) || "putchk".equals(table))
            return "جدول عملیات چک است؛ اگر این گردش لازم است، نصب ماژول چک و مجوزها را با مدیر پایگاه داده بررسی کنید.";
        if ("visit".equals(table) || "sys_mandeh_customer".equals(table))
            return "برای یک پنل اختیاری گزارش استفاده می‌شود؛ نبودنش مانع اتصال یا ورود SQL نیست؛ در صورت نیاز، نسخه و مجوز SELECT را بررسی کنید.";
        if ("sailfact_pish".equals(table) || "subsailfact_pish".equals(table))
            return "جداول توسعه‌ای پیش‌فاکتور آتیران‌اند؛ اگر این گردش فعال است، نسخه/نصب آتیران و مجوزها را با مدیر پایگاه داده بررسی کنید.";
        if ("vw_customer".equals(table) || "vw_forush_darbazezamani".equals(table))
            return "نمای گزارش اختیاری/وابسته به نسخه است؛ اگر گزارش مربوط لازم است، نام view و مجوز SELECT را با مدیر پایگاه داده بررسی کنید.";
        if ("salefacttasvieh".equals(table))
            return "شیء تسویهٔ فروش وابسته به نصب/نسخهٔ آتیران است؛ اگر گزارش تسویه لازم است، نام واقعی شیء و مجوز SELECT را بررسی کنید.";
        if (missingObjectKind(id) == MissingObjectKind.LEGACY_OR_OPTIONAL_ATIRAN)
            return "این وابستگی اختیاری/گزارشی آتیران است؛ اگر ماژول مرتبط لازم است، نام/schema و مجوز SELECT را با مدیر پایگاه داده بررسی کنید.";
        if (missingObjectKind(id) == MissingObjectKind.ATIRAN_FEATURE_DEPENDENCY)
            return "این شیء فقط برای ماژول خاص آتیران لازم است؛ اگر آن ماژول فعال است، مدیر پایگاه داده schema و مجوز SELECT را بررسی کند.";
        return "این شیء در schema مورد انتظار پیدا نشد؛ نام، schema، دیتابیس و مجوز SELECT را با مدیر پایگاه داده بررسی کنید.";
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
                .append("یادداشت: ساختارهای اختصاصی بعضی بخش‌های MEELANO هنگام استفاده از همان بخش آماده می‌شوند؛ این عیب‌یابی فقط‌خواندنی است و جدول یا دادهٔ اولیه ایجاد نمی‌کند. بررسی‌ها سلامت اتصال/شیء را می‌سنجند، نه منطق محاسبات یا صحت محتوای صفحات را.\n\n")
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
