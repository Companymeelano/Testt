package ir.meelano.manager.core;

import java.math.BigDecimal;
import java.math.BigInteger;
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

    /** Exact report money with visible unit; preserves every fractional digit in the source. */
    public static String rialExact(BigDecimal rial) {
        if (rial == null) return "ثبت نشده";
        return ltrIsolate(number(toUnitExact(rial))) + " " + unitName();
    }

    /** Persian grouped decimal with no rounding or fixed scale. */
    public static String number(BigDecimal value) {
        if (value == null) return "—";
        BigDecimal exact = value.stripTrailingZeros();
        if (exact.scale() < 0) exact = exact.setScale(0);
        String raw = exact.toPlainString();
        int dot = raw.indexOf('.');
        String integer = dot < 0 ? raw : raw.substring(0, dot);
        String fraction = dot < 0 ? "" : raw.substring(dot + 1);
        return fa(groupStr(integer) + (fraction.isEmpty() ? "" : "٫" + fraction));
    }

    /** Decimal number from a binary-double boundary, without integer/fixed-place rounding. */
    public static String number(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return "—";
        return number(BigDecimal.valueOf(value));
    }

    /** Full selected-unit Rial amount, retaining the original decimal fraction. */
    public static String rial(BigDecimal rial) {
        if (rial == null) return "ثبت نشده " + unitName();
        return number(toUnitExact(rial)) + " " + unitName();
    }

    public static String rial(double rial) {
        if (Double.isNaN(rial) || Double.isInfinite(rial)) return "— " + unitName();
        return rial(BigDecimal.valueOf(rial));
    }

    /** TextView-safe money format: exact signed number stays LTR-isolated inside an RTL label. */
    public static String rialText(double rial) {
        if (Double.isNaN(rial) || Double.isInfinite(rial)) return ltrIsolate("—") + " " + unitName();
        return rialText(BigDecimal.valueOf(rial));
    }

    public static String rialText(BigDecimal rial) {
        if (rial == null) return "ثبت نشده";
        return ltrIsolate(number(toUnitExact(rial))) + " " + unitName();
    }

    /** Isolate a numeric run for correct bidi ordering in RTL controls. */
    public static String ltrIsolate(String value) {
        return "\u2066" + (value == null ? "" : value) + "\u2069";
    }

    /** TextView-safe quantity, including a visible zero and a stable negative sign. */
    public static String qtyText(double value) {
        return ltrIsolate(qty(value));
    }

    /** Exact quantity display for SQL DECIMAL and BigDecimal-backed calculations. */
    public static String qtyText(BigDecimal value) {
        return value == null ? ltrIsolate("—") : ltrIsolate(qty(value));
    }

    /** Compact amount WITH the current unit for tiles/cards, without losing fractional digits. */
    public static String compactMoney(double rial) {
        if (Double.isNaN(rial) || Double.isInfinite(rial)) return "— " + unitName();
        return compactMoney(BigDecimal.valueOf(rial));
    }

    public static String compactMoney(BigDecimal rial) {
        if (rial == null) return "ثبت نشده " + unitName();
        return compact(toUnitExact(rial)) + " " + unitName();
    }

    /** «۱۲٬۴۵۰٬۰۰۰» or its exact decimal equivalent. */
    public static String num(double v) {
        return number(v);
    }

    public static String num(BigDecimal v) {
        return number(v);
    }

    public static String num(long v) {
        DecimalFormat f = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.US));
        return fa(f.format(v).replace(',', '٬').replace('-', '−'));
    }

    /**
     * Quantity with an explicit sign inside one LTR isolate, so the sign always hugs
     * the digits («−۹٫۸») instead of drifting to the far side of an RTL line.
     */
    public static String signedQty(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return ltrIsolate("—");
        return ltrIsolate((v < 0 ? "−" : "+") + qty(Math.abs(v)));
    }

    public static String signedQty(BigDecimal value) {
        if (value == null) return ltrIsolate("—");
        return ltrIsolate((value.signum() < 0 ? "−" : "+") + qty(value.abs()));
    }

    /** Quantity with all available decimal digits, trimmed and grouped. */
    public static String qty(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return "—";
        return qty(BigDecimal.valueOf(value));
    }

    /** Exact decimal quantity, without a fixed-scale cutoff or binary floating conversion. */
    public static String qty(BigDecimal value) {
        return number(value);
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

    private static String group(long value) {
        DecimalFormat format = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.US));
        return format.format(value).replace(',', '٬').replace('-', '−');
    }

    /** Compact display-unit amount, using exact powers-of-ten shifts (never a rounded approximation). */
    public static String compact(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return "—";
        return compact(BigDecimal.valueOf(value));
    }

    public static String compact(BigDecimal value) {
        if (value == null) return "—";
        BigDecimal absolute = value.abs();
        int shift = 0;
        String suffix = "";
        if (absolute.compareTo(new BigDecimal("1000000000000")) >= 0) {
            shift = 12;
            suffix = " هزار میلیارد";
        } else if (absolute.compareTo(new BigDecimal("1000000000")) >= 0) {
            shift = 9;
            suffix = " میلیارد";
        } else if (absolute.compareTo(new BigDecimal("1000000")) >= 0) {
            shift = 6;
            suffix = " میلیون";
        } else if (absolute.compareTo(new BigDecimal("1000")) >= 0) {
            shift = 3;
            suffix = " هزار";
        }
        BigDecimal scaled = shift == 0 ? value : value.movePointLeft(shift);
        return number(scaled) + suffix;
    }

    /** Compact amount WITH the current unit for tiles/cards: «۱۲٫۴ میلیون تومان». */
    public static String compactRial(double rial) {
        return compactMoney(rial);
    }

    public static String compactRial(BigDecimal rial) {
        return compactMoney(rial);
    }

    /** Percent with the full available fractional precision. */
    public static String pct(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return "٪—";
        return "٪" + number(value);
    }

    public static String pct(BigDecimal value) {
        return value == null ? "٪—" : "٪" + number(value);
    }

    // ---------------- amount in words ----------------
    private static final String[] W_ONES = {"", "یک", "دو", "سه", "چهار", "پنج", "شش", "هفت", "هشت", "نه", "ده",
            "یازده", "دوازده", "سیزده", "چهارده", "پانزده", "شانزده", "هفده", "هجده", "نوزده"};
    private static final String[] W_TENS = {"", "", "بیست", "سی", "چهل", "پنجاه", "شصت", "هفتاد", "هشتاد", "نود"};
    private static final String[] W_HUNDREDS = {"", "صد", "دویست", "سیصد", "چهارصد", "پانصد", "ششصد", "هفتصد", "هشتصد", "نهصد"};
    private static final String[] W_SCALE = {"", " هزار", " میلیون", " میلیارد", " هزار میلیارد"};
    private static final String[] W_FRACTION_SCALE = {"", "دهم", "صدم", "هزارم", "ده‌هزارم", "صدهزارم",
            "میلیونیم", "ده‌میلیونیم", "صدمیلیونیم", "میلیاردم", "ده‌میلیاردم", "صدمیلیاردم", "تریلیونیم"};

    private static String words999(int n) {
        StringBuilder b = new StringBuilder();
        if (n >= 100) { b.append(W_HUNDREDS[n / 100]); n %= 100; }
        if (n >= 20) { if (b.length() > 0) b.append(" و "); b.append(W_TENS[n / 10]); n %= 10; }
        if (n > 0) { if (b.length() > 0) b.append(" و "); b.append(W_ONES[n]); }
        return b.toString();
    }

    private static String integerWords(long value) {
        if (value == 0) return "صفر";
        if (value >= 1_000_000_000_000_000L) return null;
        List<String> parts = new ArrayList<>();
        int scale = 0;
        while (value > 0) {
            int chunk = (int) (value % 1000);
            if (chunk > 0) {
                if (scale >= W_SCALE.length) return null;
                parts.add(0, words999(chunk) + W_SCALE[scale]);
            }
            value /= 1000;
            scale++;
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) { if (i > 0) b.append(" و "); b.append(parts.get(i)); }
        return b.toString();
    }

    /** Amount in words follows the selected unit and retains a decimal fraction. */
    public static String words(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return "ثبت نشده " + unitName();
        return words(BigDecimal.valueOf(value));
    }

    public static String words(BigDecimal rial) {
        if (rial == null) return "ثبت نشده " + unitName();
        BigDecimal selected = toUnitExact(rial);
        boolean negative = selected.signum() < 0;
        BigDecimal absolute = selected.abs();
        BigInteger whole = absolute.toBigInteger();
        if (whole.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) > 0) return rialExact(rial);
        String wholeText = integerWords(whole.longValue());
        if (wholeText == null) return rialExact(rial);
        StringBuilder result = new StringBuilder(negative ? "منفی " : "").append(wholeText);
        BigDecimal fractional = absolute.subtract(new BigDecimal(whole)).stripTrailingZeros();
        if (fractional.signum() != 0) {
            int scale = Math.max(0, fractional.scale());
            BigInteger numerator = fractional.movePointRight(scale).toBigInteger();
            String numeratorWords = numerator.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) <= 0
                    ? integerWords(numerator.longValue()) : null;
            if (scale < W_FRACTION_SCALE.length && numeratorWords != null) {
                result.append(" و ").append(numeratorWords).append(' ').append(W_FRACTION_SCALE[scale]);
            } else {
                result.append(" و ").append(number(fractional)).append(" کسری");
            }
        }
        return result.append(' ').append(unitName()).toString();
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

}
