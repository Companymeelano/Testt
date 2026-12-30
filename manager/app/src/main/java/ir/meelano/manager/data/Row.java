package ir.meelano.manager.data;

import ir.meelano.manager.core.Diag;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.LinkedHashMap;

/** One database row: column name → value, with forgiving typed getters. */
public final class Row extends LinkedHashMap<String, Object> {
    public Row() { }

    public String s(String key) { return s(key, ""); }

    public String s(String key, String def) {
        Object v = get(key);
        if (v == null) return def;
        String t = String.valueOf(v).trim();
        return t.isEmpty() ? def : t;
    }

    public double d(String key) {
        Object v = get(key);
        if (v instanceof Number) return ((Number) v).doubleValue();
        if (v == null) return 0;
        String t = String.valueOf(v).trim()
                .replace("٬", "").replace(",", "").replace("ریال", "").replace("تومان", "").trim();
        StringBuilder b = new StringBuilder();
        for (char ch : t.toCharArray()) {
            if (ch >= '۰' && ch <= '۹') b.append((char) ('0' + (ch - '۰')));
            else if (ch >= '٠' && ch <= '٩') b.append((char) ('0' + (ch - '٠')));
            else if (ch == '٫') b.append('.');
            else b.append(ch);
        }
        try { return Double.parseDouble(b.toString().trim()); }
        catch (Exception ignored) { return 0; }
    }

    public long l(String key) { return Math.round(d(key)); }

    public int i(String key) { return (int) Math.round(d(key)); }

    /** Exact financial/numeric accessor. SQL DECIMAL values arrive as BigDecimal; malformed or absent values stay null. */
    public BigDecimal bd(String key) {
        Object value = get(key);
        if (value == null) return null;
        try {
            if (value instanceof BigDecimal) return (BigDecimal) value;
            if (value instanceof BigInteger) return new BigDecimal((BigInteger) value);
            if (value instanceof Byte || value instanceof Short || value instanceof Integer || value instanceof Long)
                return BigDecimal.valueOf(((Number) value).longValue());
            String text = String.valueOf(value).trim()
                    .replace("٬", "").replace(",", "").replace("ریال", "").replace("تومان", "").trim();
            StringBuilder normalized = new StringBuilder(text.length());
            for (int i = 0; i < text.length(); i++) {
                char ch = text.charAt(i);
                if (ch >= '۰' && ch <= '۹') normalized.append((char) ('0' + ch - '۰'));
                else if (ch >= '٠' && ch <= '٩') normalized.append((char) ('0' + ch - '٠'));
                else if (ch == '٫') normalized.append('.');
                else normalized.append(ch);
            }
            return new BigDecimal(normalized.toString());
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Return an exact integer only when the source value is mathematically integral and in range. */
    public Long exactLong(String key) {
        BigDecimal value = bd(key);
        if (value == null) return null;
        try { return value.longValueExact(); }
        catch (ArithmeticException ignored) { return null; }
    }

    public boolean has(String key) { return containsKey(key) && get(key) != null; }

    /** Raw bytes (varbinary/image columns) or null. */
    public byte[] bytes(String key) {
        try {
            Object o = get(key);
            if (o instanceof byte[]) return (byte[]) o;
        } catch (Exception ignored) { Diag.ignored("Row:46", ignored); }
        return null;
    }
}
