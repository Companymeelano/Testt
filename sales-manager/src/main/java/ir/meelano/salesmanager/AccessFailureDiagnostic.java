package ir.meelano.salesmanager;

import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** Safe diagnostic categories, not an authorization decision and never raw server messages. */
final class AccessFailureDiagnostic {
    enum Kind { PROFILE, LOGIN, DATABASE, CONNECTION, PROCEDURE_MISSING, PERMISSION, ROLE_DENIED, SCHEMA, UNKNOWN }
    private AccessFailureDiagnostic() { }
    static Kind classify(boolean profilePresent, boolean connectionOpened, Throwable failure) {
        if (!profilePresent) return Kind.PROFILE;
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = failure;
        while (current != null && seen.add(current)) {
            if (current instanceof SQLException) {
                SQLException sql = (SQLException) current;
                SQLException next = sql;
                Set<SQLException> chain = Collections.newSetFromMap(new IdentityHashMap<>());
                while (next != null && chain.add(next)) {
                    int code = next.getErrorCode();
                    if (code == 18456 || code == 18452) return Kind.LOGIN;
                    if (code == 4060) return Kind.DATABASE;
                    if (connectionOpened && code == 2812) return Kind.PROCEDURE_MISSING;
                    if (connectionOpened && code == 229) return Kind.PERMISSION;
                    if (connectionOpened && code == 51002) return Kind.ROLE_DENIED;
                    if (connectionOpened && (code == 207 || code == 208)) return Kind.SCHEMA;
                    next = next.getNextException();
                }
            }
            current = current.getCause();
        }
        return connectionOpened ? Kind.UNKNOWN : Kind.CONNECTION;
    }
    static String message(Kind kind) {
        switch (kind) {
            case PROFILE: return "پروفایل معتبر و کامل انتخاب نشده است؛ تنظیمات سرور و دیتابیس را دوباره ذخیره کنید.";
            case LOGIN: return "ورود SQL رد شد؛ نام کاربری، رمز و روش ورود SQL را با مسئول سرور بررسی کنید.";
            case DATABASE: return "دیتابیس انتخاب‌شده باز نشد؛ نام، وضعیت و دسترسی حساب SQL را بررسی کنید.";
            case CONNECTION: return "اتصال یا آزمون اولیه SQL برقرار نشد؛ شبکه، VPN، IP، پورت و تنظیمات حساب را بررسی کنید.";
            case PROCEDURE_MISSING: return "اتصال اولیه برقرار شد، اما رویه بررسی مجوز پیدا نشد؛ نصب قرارداد در دیتابیس انتخاب‌شده یا دسترسی مشاهده را مسئول سرور بررسی کند.";
            case PERMISSION: return "اتصال اولیه برقرار شد، اما اجرای رویه رد شد؛ مسئول سرور مجوز اجرای رویه را بررسی کند.";
            case ROLE_DENIED: return "اتصال اولیه برقرار شد، اما سیاست مدیر فروش دسترسی را رد کرد؛ مسئول سرور نگاشت حساب مستقل، نقش و وضعیت فعال/قفل را بررسی کند.";
            case SCHEMA: return "اتصال اولیه برقرار شد، اما شیء یا ستون لازم پیدا نشد؛ مسئول سرور سازگاری قرارداد و دیتابیس را بررسی کند.";
            default: return "اتصال اولیه برقرار شد، اما بررسی مجوز کامل نشد؛ قرارداد، مجوز و سازگاری پاسخ را با مسئول سرور بررسی کنید.";
        }
    }
}
