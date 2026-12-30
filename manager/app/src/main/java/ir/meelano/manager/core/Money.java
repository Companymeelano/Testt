package ir.meelano.manager.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Persian money / number formatting. Atiran stores Rials; the UI uses the selected display unit. */
public final class Money {
    private Money() { }

    /**
     * Display unit. Atiran stores every amount in Rials, but Iranian speakers
     * read and say Tomans, so a column of Rial figures is routinely misread by a
     * factor of ten. Defaulting to Toman and converting on the way out keeps the
     * stored data untouched while making the tables readable.
     */
    public static final int UNIT_RIAL = 0;
    public static final int UNIT_TOMAN = 1;
    private static int unit = UNIT_TOMAN;

    public static void setUnit(int u) { unit = (u == UNIT_RIAL) ? UNIT_RIAL : UNIT_TOMAN; }
    public static int unit() { return unit; }
    public static boolean isToman() { return unit == UNIT_TOMAN; }

    /** Rial amount → amount in the selected display unit. */
    public static double toUnit(double rial) { return unit == UNIT_TOMAN ? rial / 10.0 : rial; }

    /** Exact Rial → selected display unit; never routes a decimal through double. */
    public static BigDecimal toUnitExact(BigDecimal rial) {
        if (rial == null) return null;
        return unit == UNIT_TOMAN ? rial.movePointLeft(1) : rial;
    }

    /**
     * Exact report money with visible unit and up to the source precision: four decimal places
     * in Rials, or five in Tomans after the exact divide-by-ten conversion. A missing database
     * value remains visibly missing; it is never formatted as a zero.
     */
    public static String rialExact(BigDecimal rial) {
        if (rial == null) return "ثبت نشده";
        int maxScale = unit == UNIT_TOMAN ? 5 : 4;
        BigDecimal display = toUnitExact(rial).setScale(maxScale, RoundingMode.HALF_UP).stripTrailingZeros();
        if (display.scale() < 0) display = display.setScale(0);
        String raw = display.toPlainString();
        boolean negative = raw.startsWith("-");
        if (negative) raw = raw.substring(1);
        int dot = raw.indexOf('.');
        String integer = dot < 0 ? raw : raw.substring(0, dot);
        String fraction = dot < 0 ? "" : raw.substring(dot + 1);
        StringBuilder grouped = new StringBuilder(integer.length() + integer.length() / 3);
        for (int i = 0; i < integer.length(); i++) {
            if (i > 0 && (integer.length() - i) % 3 == 0) grouped.append('٬');
            grouped.append(integer.charAt(i));
        }
        String number = (negative ? "−" : "") + grouped
                + (fraction.isEmpty() ? "" : "٫" + fraction);
        return ltrIsolate(fa(number)) + " " + unitName();
    }

    /** «تومان» or «ریال». */
    public static String unitName() { return unit == UNIT_TOMAN ? "تومان" : "ریال"; }

    /** Latin digits → Persian digits. */
    public static String fa(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (char ch : s.toCharArray()) b.append(ch >= '0' && ch <= '9' ? (char) ('۰' + (ch - '0')) : ch);
        return b.toString();
    }

    /** Persian digits → Latin digits (for parsing user input). */
    public static String en(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (char ch : s.toCharArray()) {
            if (ch >= '۰' && ch <= '۹') b.append((char) ('0' + (ch - '۰')));
            else if (ch >= '٠' && ch <= '٩') b.append((char) ('0' + (ch - '٠')));
            else b.append(ch);
        }
        return b.toString();
    }

    private static String group(long v) {
        DecimalFormat f = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.US));
        return f.format(v).replace(',', '٬').replace('-', '−');
    }

    /** «۱۲٬۴۵۰٬۰۰۰ ریال» — or the Toman equivalent when Toman is selected. */
    public static String rial(double v) {
        return fa(group(Math.round(toUnit(v)))) + " " + unitName();
    }

    /** TextView-safe money format: the signed number stays LTR-isolated inside an RTL label. */
    public static String rialText(double v) {
        return ltrIsolate(fa(group(Math.round(toUnit(v))))) + " " + unitName();
    }

    /** Isolate a numeric run for correct bidi ordering in RTL controls. */
    public static String ltrIsolate(String value) {
        return "\u2066" + (value == null ? "" : value) + "\u2069";
    }

    /** TextView-safe quantity, including a visible zero and a stable negative sign. */
    public static String qtyText(double value) {
        return ltrIsolate(qty(value));
    }

    /** Compact amount WITH the current unit for tiles/cards: «۱۲٫۴ میلیون تومان». */
    public static String compactMoney(double v) {
        return compact(toUnit(v)) + " " + unitName();
    }

    /** «۱۲٬۴۵۰٬۰۰۰» */
    public static String num(double v) {
        return fa(group(Math.round(v)));
    }

    public static String num(long v) {
        return fa(group(v));
    }

    /**
     * Quantity with an explicit sign inside one LTR isolate, so the sign always hugs
     * the digits («−۹٫۸») instead of drifting to the far side of an RTL line.
     */
    public static String signedQty(double v) {
        return "\u2066" + (v < 0 ? "\u2212" : "+") + qty(Math.abs(v)) + "\u2069";
    }

    /** Quantity with up to 3 decimals, trimmed: «۱۲٫۵». */
    public static String qty(double v) {
        if (Math.abs(v - Math.round(v)) < 0.0005) return fa(group(Math.round(v)));
        String s = String.format(java.util.Locale.US, "%.3f", v);
        s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        int dot = s.indexOf('.');
        String ip = dot < 0 ? s : s.substring(0, dot);
        String fp = dot < 0 ? "" : s.substring(dot);
        return fa(groupStr(ip) + fp.replace('.', '٫'));
    }

    private static String groupStr(String ip) {
        boolean neg = ip.startsWith("-");
        if (neg) ip = ip.substring(1);
        StringBuilder b = new StringBuilder();
        int n = ip.length();
        for (int i = 0; i < n; i++) {
            if (i > 0 && (n - i) % 3 == 0) b.append('٬');
            b.append(ip.charAt(i));
        }
        return neg ? "−" + b : b.toString();
    }

    /** Compact amount for chart axes: «۱۲٫۴ میلیون». */
    public static String compact(double v) {
        double a = Math.abs(v);
        String s;
        if (a >= 1e12) s = trim(v / 1e12) + " هزار میلیارد";
        else if (a >= 1e9) s = trim(v / 1e9) + " میلیارد";
        else if (a >= 1e6) s = trim(v / 1e6) + " میلیون";
        else if (a >= 1e3) s = trim(v / 1e3) + " هزار";
        else s = trim(v);
        return fa(s);
    }

    /** Compact amount WITH the current unit for tiles/cards: «۱۲٫۴ میلیون تومان». */
    public static String compactRial(double v) {
        return compactMoney(v);
    }

    private static String trim(double v) {
        String s = String.format(Locale.US, Math.abs(v) >= 100 ? "%.0f" : "%.1f", v);
        if (s.endsWith(".0")) s = s.substring(0, s.length() - 2);
        return s.replace('.', '٫').replace('-', '−');
    }

    /** «٪۱۲٫۵» */
    public static String pct(double v) {
        String s = String.format(Locale.US, "%.1f", v);
        if (s.endsWith(".0")) s = s.substring(0, s.length() - 2);
        return "٪" + fa(s.replace('.', '٫').replace('-', '−'));
    }

    // ---------------- amount in words ----------------
    private static final String[] W_ONES = {"", "یک", "دو", "سه", "چهار", "پنج", "شش", "هفت", "هشت", "نه", "ده",
            "یازده", "دوازده", "سیزده", "چهارده", "پانزده", "شانزده", "هفده", "هجده", "نوزده"};
    private static final String[] W_TENS = {"", "", "بیست", "سی", "چهل", "پنجاه", "شصت", "هفتاد", "هشتاد", "نود"};
    private static final String[] W_HUNDREDS = {"", "صد", "دویست", "سیصد", "چهارصد", "پانصد", "ششصد", "هفتصد", "هشتصد", "نهصد"};
    private static final String[] W_SCALE = {"", " هزار", " میلیون", " میلیارد", " هزار میلیارد"};

    private static String words999(int n) {
        StringBuilder b = new StringBuilder();
        if (n >= 100) { b.append(W_HUNDREDS[n / 100]); n %= 100; }
        if (n >= 20) { if (b.length() > 0) b.append(" و "); b.append(W_TENS[n / 10]); n %= 10; }
        if (n > 0) { if (b.length() > 0) b.append(" و "); b.append(W_ONES[n]); }
        return b.toString();
    }

    /** Amount in words follows the selected display unit (database values stay in Rials). */
    public static String words(double value) {
        double selected = toUnit(value);
        long v = Math.abs(Math.round(selected));
        if (v == 0) return "صفر " + unitName();
        if (v >= 1_000_000_000_000_000L) return rial(value);
        List<String> parts = new ArrayList<>();
        int scale = 0;
        while (v > 0) {
            int chunk = (int) (v % 1000);
            if (chunk > 0) parts.add(0, words999(chunk) + W_SCALE[scale]);
            v /= 1000; scale++;
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) { if (i > 0) b.append(" و "); b.append(parts.get(i)); }
        return (selected < 0 ? "منفی " : "") + b + " " + unitName();
    }
}
