package ir.meelano.manager.core;

import android.content.Context;
import android.content.SharedPreferences;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Warehouse write engine (v28, phase 2).
 *
 * The warehouse keeper works quantity-only; the office completes prices
 * later. This engine NEVER guesses the schema: every INSERT is built from
 * the LIVE database shape (INFORMATION_SCHEMA + identity/PK/FK catalogs),
 * identity columns are excluded, vendor defaults win over zeros, single
 * letters and status codes are sampled from live rows, and foreign keys
 * fall back to a live valid value. Anything unmappable is reported in
 * Persian instead of corrupting data. All statements of one document run
 * in a single transaction (all or nothing).
 *
 * Drafts (offline-first): every document is first saved as structured JSON
 * in the app; direct posting to Atiran happens only when the shop switch
 * «ثبت مستقیم انبار» is ON (Settings, admin) — otherwise the draft waits
 * safely on the device.
 */
public final class WarehouseWriter {
    private WarehouseWriter() { }

    // ---- document types ----
    public static final String BUY = "BUY";         // supplier -> warehouse
    public static final String CUSTRET = "CUSTRET"; // customer  -> warehouse
    public static final String BUYRET = "BUYRET";   // warehouse -> supplier
    public static final String COUNT = "COUNT";     // cycle count (draft + report only)

    public static String faType(String t) {
        if (CUSTRET.equals(t)) return "برگشت از مشتری";
        if (BUYRET.equals(t)) return "برگشت از خرید";
        if (COUNT.equals(t)) return "شمارش انبار";
        return "خرید";
    }

    public static String faReceiptTitle(String t) {
        if (CUSTRET.equals(t)) return "رسید برگشت از مشتری";
        if (BUYRET.equals(t)) return "حواله برگشت به تأمین‌کننده";
        return "رسید ورود کالا";
    }

    /** Smart deliverer/receiver wording per document type. */
    public static String faPartyRole(String t) {
        if (CUSTRET.equals(t)) return "تحویل‌دهنده (مشتری / راننده)";
        if (BUYRET.equals(t)) return "تحویل‌گیرنده (تأمین‌کننده)";
        return "تحویل‌دهنده (تأمین‌کننده)";
    }

    // ---- draft JSON keys ----
    public static final String D_TYPE = "type";
    public static final String D_DATE = "date";
    public static final String D_PSHMO = "partyShmo";
    public static final String D_PNAME = "partyName";
    public static final String D_PNEW = "partyNew";   // JSONObject or null
    public static final String D_ANBAR = "anbarId";
    public static final String D_ANBARNAME = "anbarName";
    public static final String D_USER = "user";
    public static final String D_DESC = "desc";
    public static final String D_LINES = "lines";
    public static final String D_NO = "draftNo";
    public static final String D_CREATED = "createdAt";
    public static final String L_SHKA = "shka";
    public static final String L_NAKA = "naka";
    public static final String L_QTY = "qty";
    public static final String L_UNIT = "unit";
    public static final String L_NEW = "isNew";
    public static final String L_NNAME = "newName";
    public static final String L_NUNIT = "newUnit";
    public static final String L_NGROUP = "newGroupId";
    public static final String L_NGROUPNAME = "newGroupName";
    public static final String L_PRICE = "price";       // office completion (Takmil)
    public static final String L_COUNTED = "counted";   // cycle count qty
    public static final String L_STOCK = "stock";       // system stock at count

    // ================= draft store (private prefs) =================

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("meelano_wh", Context.MODE_PRIVATE);
    }

    /** Save (insert or replace by draftNo). Returns the draftNo. */
    public static int saveDraft(Context c, JSONObject doc) {
        try {
            List<JSONObject> all = listDrafts(c);
            int no = doc.optInt(D_NO, 0);
            if (no <= 0) {
                no = prefs(c).getInt("draft_seq", 0) + 1;
                prefs(c).edit().putInt("draft_seq", no).apply();
                doc.put(D_NO, no);
                doc.put(D_CREATED, System.currentTimeMillis());
            }
            boolean replaced = false;
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).optInt(D_NO, -1) == no) {
                    all.set(i, doc);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) all.add(0, doc);
            JSONArray arr = new JSONArray();
            for (JSONObject o : all) arr.put(o);
            prefs(c).edit().putString("drafts", arr.toString()).apply();
            return no;
        } catch (Exception e) {
            return 0;
        }
    }

    public static List<JSONObject> listDrafts(Context c) {
        List<JSONObject> out = new ArrayList<>();
        try {
            String raw = prefs(c).getString("drafts", "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) out.add(o);
            }
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:136", ignored); }
        return out;
    }

    public static JSONObject getDraft(Context c, int draftNo) {
        for (JSONObject o : listDrafts(c)) {
            if (o.optInt(D_NO, -1) == draftNo) return o;
        }
        return null;
    }

    public static void deleteDraft(Context c, int draftNo) {
        try {
            List<JSONObject> keep = new ArrayList<>();
            for (JSONObject o : listDrafts(c)) {
                if (o.optInt(D_NO, -1) != draftNo) keep.add(o);
            }
            JSONArray arr = new JSONArray();
            for (JSONObject o : keep) arr.put(o);
            prefs(c).edit().putString("drafts", arr.toString()).apply();
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:156", ignored); }
    }

    // ---- handover log (which invoices were handed over, per day) ----

    /** Back-compat form without a worker or an item breakdown. */
    public static void markHanded(Context c, String shfacfo, String cust,
            String receiver, String user) {
        markHanded(c, Jalali.todayStr(), shfacfo, cust, receiver, user, "", "");
    }

    /** Back-compat form with a worker and item breakdown, dated today. */
    public static void markHanded(Context c, String shfacfo, String cust,
            String receiver, String user, String worker, String items) {
        markHanded(c, Jalali.todayStr(), shfacfo, cust, receiver, user, worker, items);
    }

    /**
     * Record a handover locally before attempting the network. The supplied invoice day is
     * preserved (older, still-unconfirmed deliveries can be recorded honestly), and every
     * event is placed in a durable outbox until the shared side table confirms it.
     */
    public static void markHanded(Context c, String day, String shfacfo, String cust,
            String receiver, String user, String worker, String items) {
        try {
            String d = Jalali.normalizeDate(day);
            String no = shfacfo == null ? "" : shfacfo.trim();
            if (no.isEmpty()) return;
            String key = "hand_" + d.replace("/", "");
            String cur = prefs(c).getString(key, ",");
            if (!cur.contains("," + no + ",")) {
                prefs(c).edit().putString(key, cur + no + ",").apply();
            }
            JSONObject e = new JSONObject();
            e.put("dt", d);
            e.put("no", no);
            e.put("cust", cust == null ? "" : cust);
            e.put("receiver", receiver == null ? "" : receiver);
            e.put("user", user == null ? "" : user);
            e.put("worker", worker == null ? "" : worker);
            e.put("items", items == null ? "" : items);
            e.put("ts", System.currentTimeMillis());
            e.put("sync", "pending");

            JSONArray log = new JSONArray(prefs(c).getString("handlog", "[]"));
            log.put(e);
            while (log.length() > 300) log.remove(0);
            JSONArray outbox = new JSONArray(prefs(c).getString("handover_outbox", "[]"));
            if (!hasHandover(outbox, d, no)) outbox.put(new JSONObject(e.toString()));
            prefs(c).edit()
                    .putString("handlog", log.toString())
                    .putString("handover_outbox", outbox.toString())
                    .apply();
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:209", ignored); }
    }

    /** Durable local handover events which have not yet been confirmed on the shared table. */
    public static List<JSONObject> pendingHandovers(Context c) {
        List<JSONObject> out = new ArrayList<>();
        try {
            SharedPreferences p = prefs(c);
            JSONArray queue = new JSONArray(p.getString("handover_outbox", "[]"));
            // Migrate handovers made by an older build. HandoverDb is idempotent, so retrying
            // historical rows only fills in the shared status on other devices.
            if (!p.getBoolean("handover_outbox_migrated", false)) {
                JSONArray log = new JSONArray(p.getString("handlog", "[]"));
                for (int i = 0; i < log.length(); i++) {
                    JSONObject e = log.optJSONObject(i);
                    if (e == null) continue;
                    String d = e.optString("dt", "").trim();
                    String no = e.optString("no", "").trim();
                    if (!d.isEmpty() && !no.isEmpty() && !"synced".equals(e.optString("sync", ""))
                            && !hasHandover(queue, d, no)) {
                        JSONObject copy = new JSONObject(e.toString());
                        copy.put("sync", "pending");
                        queue.put(copy);
                    }
                }
                p.edit().putString("handover_outbox", queue.toString())
                        .putBoolean("handover_outbox_migrated", true).apply();
            }
            for (int i = 0; i < queue.length(); i++) {
                JSONObject e = queue.optJSONObject(i);
                if (e != null) out.add(new JSONObject(e.toString()));
            }
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:241", ignored); }
        return out;
    }

    /** Drop one confirmed event from the durable outbox and mark its history row synced. */
    public static void markHandoverSynced(Context c, String day, String shfacfo) {
        try {
            String d = Jalali.normalizeDate(day);
            String no = shfacfo == null ? "" : shfacfo.trim();
            JSONArray queue = new JSONArray(prefs(c).getString("handover_outbox", "[]"));
            JSONArray keep = new JSONArray();
            for (int i = 0; i < queue.length(); i++) {
                JSONObject e = queue.optJSONObject(i);
                if (e == null) continue;
                if (!d.equals(e.optString("dt", "")) || !no.equals(e.optString("no", ""))) keep.put(e);
            }
            JSONArray log = new JSONArray(prefs(c).getString("handlog", "[]"));
            for (int i = 0; i < log.length(); i++) {
                JSONObject e = log.optJSONObject(i);
                if (e != null && d.equals(e.optString("dt", "")) && no.equals(e.optString("no", "")))
                    e.put("sync", "synced");
            }
            prefs(c).edit().putString("handover_outbox", keep.toString())
                    .putString("handlog", log.toString()).apply();
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:265", ignored); }
    }

    private static boolean hasHandover(JSONArray arr, String day, String no) {
        if (arr == null) return false;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject e = arr.optJSONObject(i);
            if (e != null && day.equals(e.optString("dt", "")) && no.equals(e.optString("no", "")))
                return true;
        }
        return false;
    }

    /**
     * Invoice numbers handed over on a given Jalali day, from this device's own
     * log. This is the offline source of truth and the fallback whenever the
     * shared table cannot be reached.
     */
    public static Set<String> handedOn(Context c, String day) {
        Set<String> out = new HashSet<>();
        try {
            String cur = prefs(c).getString("hand_" + day.replace("/", ""), ",");
            for (String p : cur.split(",")) if (!p.isEmpty()) out.add(p);
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:288", ignored); }
        return out;
    }

    public static boolean handedToday(Context c, String shfacfo) {
        return handedOn(c, Jalali.todayStr()).contains(shfacfo);
    }

    // ================= live schema =================

    public static final class Col {
        public String name = "";
        public String type = "";
        public int precision;
        public int scale;
        public boolean nullable = true;
        public boolean hasDefault;
        public boolean identity;
        public boolean pk;
        /** "table.column" or null. */
        public String fkRef;
    }

    /** Full live shape of one table (empty when the table is missing). */
    public static List<Col> shape(Connection c, String table) {
        Map<String, Col> cols = new LinkedHashMap<>();
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            ps = c.prepareStatement("SELECT COLUMN_NAME, DATA_TYPE, IS_NULLABLE, COLUMN_DEFAULT, NUMERIC_PRECISION, NUMERIC_SCALE"
                    + " FROM INFORMATION_SCHEMA.COLUMNS"
                    + " WHERE TABLE_SCHEMA='dbo' AND TABLE_NAME=? ORDER BY ORDINAL_POSITION");
            ps.setString(1, table);
            rs = ps.executeQuery();
            while (rs.next()) {
                Col col = new Col();
                col.name = rs.getString(1);
                col.type = rs.getString(2) == null ? "" : rs.getString(2).toLowerCase(Locale.US);
                col.nullable = !"NO".equalsIgnoreCase(rs.getString(3));
                col.hasDefault = rs.getString(4) != null;
                col.precision = rs.getInt(5);
                col.scale = rs.getInt(6);
                cols.put(col.name.toLowerCase(Locale.US), col);
            }
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:328", ignored); } finally {
            closeQuiet(rs);
            closeQuiet(ps);
            rs = null;
            ps = null;
        }
        if (cols.isEmpty()) return new ArrayList<>();
        try {
            ps = c.prepareStatement("SELECT c.name FROM sys.identity_columns ic"
                    + " JOIN sys.columns c ON c.object_id=ic.object_id AND c.column_id=ic.column_id"
                    + " WHERE ic.object_id=OBJECT_ID('dbo.[" + table.replace("]", "]]") + "]')");
            rs = ps.executeQuery();
            while (rs.next()) {
                Col col = cols.get(rs.getString(1).toLowerCase(Locale.US));
                if (col != null) col.identity = true;
            }
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:345", ignored); } finally {
            closeQuiet(rs);
            closeQuiet(ps);
            rs = null;
            ps = null;
        }
        try {
            ps = c.prepareStatement("SELECT c.name FROM sys.key_constraints kc"
                    + " JOIN sys.index_columns ic ON ic.object_id=kc.parent_object_id AND ic.index_id=kc.unique_index_id"
                    + " JOIN sys.columns c ON c.object_id=ic.object_id AND c.column_id=ic.column_id"
                    + " WHERE kc.type='PK' AND kc.parent_object_id=OBJECT_ID('dbo.["
                    + table.replace("]", "]]") + "]')");
            rs = ps.executeQuery();
            while (rs.next()) {
                Col col = cols.get(rs.getString(1).toLowerCase(Locale.US));
                if (col != null) col.pk = true;
            }
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:363", ignored); } finally {
            closeQuiet(rs);
            closeQuiet(ps);
            rs = null;
            ps = null;
        }
        try {
            ps = c.prepareStatement("SELECT c.name, OBJECT_NAME(f.referenced_object_id), rc.name"
                    + " FROM sys.foreign_keys f"
                    + " JOIN sys.foreign_key_columns fc ON fc.constraint_object_id=f.object_id"
                    + " JOIN sys.columns c ON c.object_id=fc.parent_object_id AND c.column_id=fc.parent_column_id"
                    + " JOIN sys.columns rc ON rc.object_id=fc.referenced_object_id AND rc.column_id=fc.referenced_column_id"
                    + " WHERE f.parent_object_id=OBJECT_ID('dbo.[" + table.replace("]", "]]") + "]')");
            rs = ps.executeQuery();
            while (rs.next()) {
                Col col = cols.get(rs.getString(1).toLowerCase(Locale.US));
                if (col != null) col.fkRef = rs.getString(2) + "." + rs.getString(3);
            }
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:382", ignored); } finally {
            closeQuiet(rs);
            closeQuiet(ps);
        }
        return new ArrayList<>(cols.values());
    }

    /** Enabled trigger names on the table (for the dry-run warning). */
    public static List<String> triggers(Connection c, String table) {
        List<String> out = new ArrayList<>();
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            ps = c.prepareStatement("SELECT name FROM sys.triggers WHERE parent_id=OBJECT_ID('dbo.["
                    + table.replace("]", "]]") + "]') AND is_disabled=0");
            rs = ps.executeQuery();
            while (rs.next()) out.add(rs.getString(1));
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:400", ignored); } finally {
            closeQuiet(rs);
            closeQuiet(ps);
        }
        return out;
    }

    /** Next manual number for a numeric key column (MAX+1). */
    public static long nextNum(Connection c, String table, String col) throws Exception {
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            ps = c.prepareStatement("SELECT ISNULL(MAX([" + col.replace("]", "]]") + "]),0)"
                    + " FROM dbo.[" + table.replace("]", "]]") + "]");
            rs = ps.executeQuery();
            long mx = rs.next() ? rs.getLong(1) : 0;
            return mx + 1;
        } finally {
            closeQuiet(rs);
            closeQuiet(ps);
        }
    }

    /** One live non-null sample of a column, or null. */
    public static String liveSample(Connection c, String table, String col) {
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            ps = c.prepareStatement("SELECT TOP 1 [" + col.replace("]", "]]")
                    + "] FROM dbo.[" + table.replace("]", "]]")
                    + "] WHERE [" + col.replace("]", "]]") + "] IS NOT NULL");
            rs = ps.executeQuery();
            if (rs.next()) {
                Object o = rs.getObject(1);
                return o == null ? null : String.valueOf(o);
            }
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:437", ignored); }
        finally {
            closeQuiet(rs);
            closeQuiet(ps);
        }
        return null;
    }

    /** A live valid value for an FK column (MIN of the referenced key), or null. */
    public static String liveFkValue(Connection c, String fkRef) {
        if (fkRef == null || !fkRef.contains(".")) return null;
        String[] parts = fkRef.split("\\.", 2);
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            ps = c.prepareStatement("SELECT TOP 1 [" + parts[1].replace("]", "]]")
                    + "] FROM dbo.[" + parts[0].replace("]", "]]")
                    + "] WHERE [" + parts[1].replace("]", "]]") + "] IS NOT NULL ORDER BY 1");
            rs = ps.executeQuery();
            if (rs.next()) {
                Object o = rs.getObject(1);
                return o == null ? null : String.valueOf(o);
            }
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:460", ignored); } finally {
            closeQuiet(rs);
            closeQuiet(ps);
        }
        return null;
    }

    // ================= INSERT builder =================

    public static final class Stmt {
        public String sql = "";
        public List<Object> binds = new ArrayList<>();
    }

    /** Map one column to a value. SKIP = omit (identity / default wins). */
    private static final Object SKIP = new Object();

    private static boolean isNum(String type) {
        return type.contains("int") || type.contains("money") || type.contains("decimal")
                || type.contains("numeric") || type.contains("float") || type.contains("real");
    }

    private static boolean isExactDecimal(String type) {
        return type.contains("money") || type.contains("decimal") || type.contains("numeric");
    }

    public static boolean fitsSqlDecimal(BigDecimal value, int precision, int scale) {
        if (value == null || precision <= 0 || scale < 0 || scale > precision) return false;
        BigDecimal normalized = value.stripTrailingZeros();
        int integerDigits = normalized.signum() == 0 ? 0
                : Math.max(0, normalized.precision() - normalized.scale());
        return normalized.scale() <= scale && integerDigits <= precision - scale;
    }

    /** Whether an amount is exactly representable by a supported SQL numeric type. */
    public static boolean fitsSqlAmount(BigDecimal value, String sqlType, int precision, int scale) {
        if (value == null || sqlType == null) return false;
        String type = sqlType.toLowerCase(Locale.US);
        BigDecimal normalized = value.stripTrailingZeros();
        if (type.equals("decimal") || type.equals("numeric"))
            return fitsSqlDecimal(normalized, precision, scale);
        if (type.equals("money") || type.equals("smallmoney")) {
            int moneyScale = scale >= 0 && precision > 0 ? scale : 4;
            BigDecimal minimum = type.equals("smallmoney")
                    ? new BigDecimal("-214748.3648")
                    : new BigDecimal("-922337203685477.5808");
            BigDecimal maximum = type.equals("smallmoney")
                    ? new BigDecimal("214748.3647")
                    : new BigDecimal("922337203685477.5807");
            return moneyScale <= 4 && normalized.scale() <= moneyScale
                    && normalized.compareTo(minimum) >= 0 && normalized.compareTo(maximum) <= 0
                    && (precision <= 0 || fitsSqlDecimal(normalized, precision, scale));
        }
        BigDecimal limit;
        BigDecimal minimum = BigDecimal.ZERO;
        if (type.equals("tinyint")) {
            limit = new BigDecimal("255");
        } else if (type.equals("smallint")) {
            minimum = new BigDecimal("-32768");
            limit = new BigDecimal("32767");
        } else if (type.equals("int")) {
            minimum = new BigDecimal("-2147483648");
            limit = new BigDecimal("2147483647");
        } else if (type.equals("bigint")) {
            minimum = new BigDecimal("-9223372036854775808");
            limit = new BigDecimal("9223372036854775807");
        } else {
            return false; // float/real cannot promise exact decimal round-trips
        }
        return normalized.scale() <= 0 && normalized.compareTo(minimum) >= 0
                && normalized.compareTo(limit) <= 0;
    }

    private static boolean fitsDecimal(Col col, BigDecimal value) {
        if (col == null || value == null) return false;
        if (col.precision > 0 && !fitsSqlDecimal(value, col.precision, col.scale)) return false;
        if (col.type.contains("smallmoney"))
            return value.compareTo(new BigDecimal("-214748.3648")) >= 0
                    && value.compareTo(new BigDecimal("214748.3647")) <= 0;
        if ("money".equals(col.type))
            return value.compareTo(new BigDecimal("-922337203685477.5808")) >= 0
                    && value.compareTo(new BigDecimal("922337203685477.5807")) <= 0;
        return true; // legacy metadata may omit precision for other exact numeric types
    }

    private static String normalizeDecimal(String raw) {
        return Money.en(raw == null ? "" : raw)
                .replace(",", "").replace("٬", "").replace("،", "")
                .replace("٫", ".").trim();
    }

    /** Parse a user-entered decimal after normalizing Persian digits and separators. */
    public static BigDecimal parseDecimalInput(String raw) {
        String normalized = normalizeDecimal(raw);
        if (normalized.isEmpty()) throw new NumberFormatException("empty decimal");
        return new BigDecimal(normalized);
    }

    private static BigDecimal decimalInput(String raw) {
        return normalizeDecimal(raw).isEmpty() ? BigDecimal.ZERO : parseDecimalInput(raw);
    }

    private static boolean isBit(String type) {
        return type.contains("bit");
    }

    private static boolean isDate(String type) {
        return type.contains("date") || type.contains("time");
    }

    @SuppressWarnings("unchecked")
    private static Object mapCol(Connection c, String table, Col col, Map<String, Object> ctx,
            List<String> warnings) {
        if (col.identity) return SKIP;
        // Vendor defaults always win unless we carry a REAL value for this column.
        String n = col.name.toLowerCase(Locale.US);
        Object real = null;
        // --- document numbers (PK cols take OWN numbers, ref cols take HEADER refs) ---
        if (n.equals("shfackh") || n.equals("shfacfo") || n.equals("sh_f")) {
            real = col.pk ? ctx.get("ownDoc") : ctx.get("docNo");
            if (real == null) real = ctx.get("docNo");
        } else if (n.equals("rdf__") || n.equals("rdf")) {
            real = col.pk ? ctx.get("ownRdf") : ctx.get("hdrRdf");
            if (real == null) real = ctx.get("hdrRdf");
        }
        // --- party / user / warehouse ---
        if (real == null && (n.equals("shmo") || n.equals("sh_mo"))) real = ctx.get("party");
        if (real == null && (n.equals("t_tafsil") || n.equals("tafsilid")) && ctx.containsKey("party"))
            real = SKIP; // supplier-side tafsil links stay for the office
        if (real == null && (n.equals("userid") || n.equals("user_id")
                || n.equals("taeeduserid") || n.equals("user_f"))) {
            real = ctx.get("uid");
            if (real == null || "0".equals(String.valueOf(real))) real = SKIP;
        }
        if (real == null && (n.startsWith("user") || n.equals("panevis"))) {
            real = n.equals("panevis") ? SKIP : ctx.get("user");
        }
        if (real == null && n.contains("anbar")) real = ctx.get("anbar");
        // --- dates ---
        if (real == null && (isDate(col.type) || n.equals("date") || n.equals("done_date")
                || n.equals("date_f") || n.equals("stdate") || n.equals("start_date"))) {
            real = ctx.get("today");
        }
        // --- line item ---
        if (real == null && (n.equals("shka") || n.equals("kala") || n.equals("kala_rdf")))
            real = ctx.get("shka");
        if (real == null && (n.equals("naka") || n.equals("kala_name"))) real = ctx.get("naka");
        if (real == null && (n.equals("tedvah") || n.equals("tedjoz") || n.equals("tedad")
                || n.equals("meghdar") || n.equals("qty")))
            real = ctx.get("qty");
        if (real == null && (n.equals("vahsanj") || n.equals("bastebandi") || n.equals("unit")
                || n.equals("vah"))) real = ctx.get("unit");
        if (real == null && (n.equals("lineno") || n.equals("radif"))) real = ctx.get("lineNo");
        // --- product master (quick-create) ---
        if (real == null && ctx.containsKey("p_name") && (n.equals("naka") || n.equals("coka")))
            real = ctx.get("p_name");
        if (real == null && ctx.containsKey("p_unit") && n.equals("vahsanj")) real = ctx.get("p_unit");
        if (real == null && ctx.containsKey("p_group") && n.contains("group")) real = ctx.get("p_group");
        // --- customer master (quick-create) ---
        if (real == null && ctx.containsKey("c_name") && (n.equals("moname") || n.equals("name")))
            real = ctx.get("c_name");
        if (real == null && ctx.containsKey("c_cell")
                && (n.equals("cell") || n.equals("tell1"))) real = ctx.get("c_cell");
        if (real == null && ctx.containsKey("c_group") && n.contains("group")) real = ctx.get("c_group");
        if (real == null && ctx.containsKey("c_vis") && n.contains("vis")) real = ctx.get("c_vis");
        if (real == null && ctx.containsKey("c_addr") && n.equals("addre")) real = ctx.get("c_addr");
        // --- return flag on pre-invoice headers ---
        if (real == null && (n.equals("isret") || n.equals("is_ret"))) {
            real = ctx.get("isRet");
            if (real == null) real = SKIP;
        }
        if (real != null && real != SKIP) return coerce(col, real);
        if (col.hasDefault) return SKIP;
        if (col.nullable) return SKIP;
        // Required with no default: type-safe zero + live sampling for flags.
        if (isBit(col.type)) return 0;
        if (isNum(col.type)) {
            if (col.fkRef != null) {
                String fk = liveFkValue(c, col.fkRef);
                if (fk != null) {
                    warnings.add(col.name + " ← " + col.fkRef + " (" + fk + ")");
                    return coerce(col, fk);
                }
                warnings.add("مقدار معتبر برای " + col.name + " یافت نشد؛ صفر گذاشته شد");
            }
            return 0;
        }
        if (isDate(col.type)) return ctx.get("today");
        // Single-letter flags: sample the live convention.
        if (n.equals("active") || n.equals("ismodify") || n.equals("isret")
                || n.equals("tasvieh") || n.equals("special") || n.equals("is_taeed")) {
            String live = liveSample(c, table, col.name);
            if (live != null && live.length() == 1) return live;
            return n.equals("active") ? "1" : "0";
        }
        return "";
    }

    private static Object coerce(Col col, Object v) {
        if (v == null) return SKIP;
        String s = String.valueOf(v).trim();
        if (isBit(col.type)) return ("1".equals(s) || "true".equalsIgnoreCase(s)) ? 1 : 0;
        if ("float".equals(col.type) || "real".equals(col.type))
            throw new IllegalArgumentException("ستون «" + col.name
                    + "» از نوع شناور است و ذخیرهٔ دقیق اعشاری را تضمین نمی‌کند.");
        try {
            if (col.type.contains("bigint") || col.type.contains("int"))
                return Long.parseLong(s);
            if (isExactDecimal(col.type)) {
                BigDecimal exact = v instanceof BigDecimal ? (BigDecimal) v : parseDecimalInput(s);
                if (!fitsDecimal(col, exact))
                    throw new IllegalArgumentException("مقدار عددی از ظرفیت یا دقت ستون «" + col.name + "» بیشتر است.");
                return exact;
            }
            if (isNum(col.type)) return Double.parseDouble(s);
        } catch (NumberFormatException invalid) {
            if (isExactDecimal(col.type))
                throw new IllegalArgumentException("مقدار عددی ستون «" + col.name + "» نامعتبر است.");
            if (isNum(col.type))
                throw new IllegalArgumentException("مقدار ستون «" + col.name + "» با نوع عددی آن سازگار نیست.");
        }
        return s;
    }

    private static Stmt buildInsert(Connection c, String table, List<Col> shape,
            Map<String, Object> ctx, List<String> warnings) throws Exception {
        StringBuilder cols = new StringBuilder();
        StringBuilder vals = new StringBuilder();
        List<Object> binds = new ArrayList<>();
        for (Col col : shape) {
            Object v = mapCol(c, table, col, ctx, warnings);
            if (v == SKIP) continue;
            if (cols.length() > 0) {
                cols.append(", ");
                vals.append(", ");
            }
            cols.append("[").append(col.name.replace("]", "]]")).append("]");
            vals.append("?");
            binds.add(v);
        }
        if (binds.isEmpty()) throw new Exception("no mappable columns in " + table);
        Stmt st = new Stmt();
        st.sql = "INSERT INTO dbo.[" + table.replace("]", "]]") + "] (" + cols + ") VALUES (" + vals + ")";
        st.binds = binds;
        return st;
    }

    /**
     * Build all statements for one warehouse document (new masters first,
     * then header, then lines). Throws with a Persian message when the
     * target tables are absent.
     */
    public static List<Stmt> buildDoc(Connection c, JSONObject doc, int uid, String user,
            List<String> warnings) throws Exception {
        String type = doc.optString(D_TYPE, BUY);
        boolean salesSide = CUSTRET.equals(type);
        String hTable = salesSide ? "sailfact_pish" : "buyfact_pish";
        String lTable = salesSide ? "subsailfact_pish" : "subbuyfact_pish";
        List<Col> hShape = shape(c, hTable);
        List<Col> lShape = shape(c, lTable);
        if (hShape.isEmpty()) throw new Exception("جدول " + hTable + " در این دیتابیس نیست");
        if (lShape.isEmpty()) throw new Exception("جدول " + lTable + " در این دیتابیس نیست");
        List<String> hTrg = triggers(c, hTable);
        List<String> lTrg = triggers(c, lTable);
        if (!hTrg.isEmpty() || !lTrg.isEmpty()) {
            warnings.add("روی این جدول‌ها تریگر فعال است (" + (hTrg.isEmpty() ? "—" : hTrg.get(0))
                    + ")؛ ثبت با احتیاط انجام می‌شود");
        }
        List<Stmt> out = new ArrayList<>();
        // --- new party (customer/supplier quick-create) ---
        String party = doc.optString(D_PSHMO, "");
        JSONObject partyNew = doc.optJSONObject(D_PNEW);
        if ((party.isEmpty() || "0".equals(party)) && partyNew != null) {
            List<Col> cShape = shape(c, "CUSTOMERS");
            if (cShape.isEmpty()) throw new Exception("جدول CUSTOMERS در این دیتابیس نیست");
            String idCol = findCol(cShape, "shmo", "SHMO", "id");
            long newId = nextNum(c, "CUSTOMERS", idCol);
            Map<String, Object> ctx = baseCtx(uid, user);
            ctx.put("party", newId);
            ctx.put("c_name", partyNew.optString("name", ""));
            ctx.put("c_cell", partyNew.optString("cell", ""));
            ctx.put("c_group", partyNew.optLong("group", 0));
            ctx.put("c_vis", partyNew.optLong("vis", 0));
            ctx.put("c_addr", partyNew.optString("addr", ""));
            putId(ctx, cShape, idCol, newId);
            out.add(buildInsert(c, "CUSTOMERS", cShape, ctx, warnings));
            party = String.valueOf(newId);
        }
        if (party.isEmpty()) throw new Exception("طرف سند مشخص نیست");
        // --- new products (quick-create) ---
        JSONArray lines = doc.optJSONArray(D_LINES);
        if (lines == null || lines.length() == 0) throw new Exception("سند قلم ندارد");
        List<Col> iShape = null;
        long nextProductId = 0;
        boolean productIdInitialized = false;
        for (int i = 0; i < lines.length(); i++) {
            JSONObject ln = lines.optJSONObject(i);
            if (ln == null || !ln.optBoolean(L_NEW, false)) continue;
            if (iShape == null) {
                iShape = shape(c, "inventory");
                if (iShape.isEmpty()) throw new Exception("جدول inventory در این دیتابیس نیست");
            }
            String idCol = findCol(iShape, "shka", "SHKA", "code");
            if (!productIdInitialized) {
                nextProductId = nextNum(c, "inventory", idCol);
                productIdInitialized = true;
            }
            long newId = nextProductId++;
            Map<String, Object> ctx = baseCtx(uid, user);
            ctx.put("p_name", ln.optString(L_NNAME, ""));
            ctx.put("p_unit", ln.optString(L_NUNIT, ""));
            ctx.put("p_group", ln.optLong(L_NGROUP, 0));
            putId(ctx, iShape, idCol, newId);
            out.add(buildInsert(c, "inventory", iShape, ctx, warnings));
            ln.put(L_SHKA, String.valueOf(newId));
            ln.put(L_NAKA, ln.optString(L_NNAME, ""));
        }
        // --- header ---
        String noCol = findCol(hShape, "shfackh", "shfacfo", "sh_f", "no");
        String rdfCol = matchCol(hShape, "rdf__", "rdf");
        long docNo = nextNum(c, hTable, noCol);
        long hdrRdf = docNo;
        if (rdfCol != null && !rdfCol.equalsIgnoreCase(noCol)) {
            hdrRdf = nextNum(c, hTable, rdfCol);
        }
        Map<String, Object> hctx = baseCtx(uid, user);
        hctx.put("party", party);
        hctx.put("docNo", docNo);
        hctx.put("hdrRdf", hdrRdf);
        hctx.put("ownDoc", docNo);
        hctx.put("ownRdf", hdrRdf);
        hctx.put("anbar", doc.optString(D_ANBAR, ""));
        if (CUSTRET.equals(type) || BUYRET.equals(type)) hctx.put("isRet", "1");
        out.add(buildInsert(c, hTable, hShape, hctx, warnings));
        // --- lines (each line gets its own fresh row number) ---
        String lineIdCol = matchCol(lShape, "rdf");
        Col lineIdMetadata = column(lShape, lineIdCol);
        long nextLineId = lineIdCol == null ? 0 : nextNum(c, lTable, lineIdCol);
        for (int i = 0; i < lines.length(); i++) {
            JSONObject ln = lines.optJSONObject(i);
            if (ln == null) continue;
            long lineId = lineIdCol == null ? (docNo * 1000 + i + 1) : nextLineId++;
            Map<String, Object> lctx = baseCtx(uid, user);
            lctx.put("party", party);
            lctx.put("docNo", docNo);
            lctx.put("hdrRdf", hdrRdf);
            lctx.put("ownDoc", docNo);
            lctx.put("ownRdf", lineId);
            lctx.put("anbar", doc.optString(D_ANBAR, ""));
            lctx.put("shka", ln.optString(L_SHKA, ""));
            lctx.put("naka", ln.optString(L_NAKA, ""));
            lctx.put("qty", decimalInput(ln.optString(L_QTY, "0")).toPlainString());
            lctx.put("unit", ln.optString(L_UNIT, ""));
            lctx.put("lineNo", i + 1);
            if (CUSTRET.equals(type) || BUYRET.equals(type)) lctx.put("isRet", "1");
            out.add(buildInsert(c, lTable, lShape, lctx, warnings));
            if (lineIdMetadata != null && lineIdMetadata.pk && !lineIdMetadata.identity) {
                ln.put("_postedRdf", lineId);
            }
        }
        warnings.add(0, "شماره سند: " + docNo);
        try {
            doc.put("_postedNo", docNo);
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:726", ignored); }
        return out;
    }

    private static Map<String, Object> baseCtx(int uid, String user) {
        Map<String, Object> ctx = new LinkedHashMap<>();
        ctx.put("today", Jalali.todayStr());
        ctx.put("todayG", Jalali.todayGregorian());
        ctx.put("uid", uid);
        ctx.put("user", user == null ? "" : user);
        return ctx;
    }

    private static String findCol(List<Col> shape, String... candidates) throws Exception {
        String hit = matchCol(shape, candidates);
        if (hit == null) throw new Exception("ستون " + candidates[0] + " یافت نشد");
        return hit;
    }

    private static String matchCol(List<Col> shape, String... candidates) {
        for (String want : candidates) {
            for (Col col : shape) {
                if (col.name.equalsIgnoreCase(want)) return col.name;
            }
        }
        return null;
    }

    private static Col column(List<Col> shape, String name) {
        if (name == null) return null;
        for (Col col : shape) if (col.name.equalsIgnoreCase(name)) return col;
        return null;
    }

    private static void requireSqlAmountFits(Col col, BigDecimal value) throws Exception {
        if (col == null || !fitsSqlAmount(value, col.type, col.precision, col.scale))
            throw new Exception("مقدار عددی با ظرفیت یا نوع دقیق ستون «"
                    + (col == null ? "نامشخص" : col.name) + "» سازگار نیست؛ تغییری ثبت نشد");
    }

    private static List<Col> headerTotalColumns(List<Col> shape) {
        String[] names = {"sumlineall", "all", "jam", "mablagh", "total", "jamkol", "sumall"};
        List<Col> found = new ArrayList<>();
        for (String candidate : names) {
            String name = matchCol(shape, candidate);
            Col col = column(shape, name);
            if (col != null) found.add(col);
        }
        return found;
    }

    /** Force an explicit id value for a master-table key column. */
    private static void putId(Map<String, Object> ctx, List<Col> shape, String idCol, long id) {
        String n = idCol.toLowerCase(Locale.US);
        if (n.equals("shka")) ctx.put("shka", id);
        else if (n.equals("shmo")) ctx.put("party", id);
        else {
            ctx.put("ownDoc", id);
            ctx.put("ownRdf", id);
        }
    }

    /** Execute all statements in ONE transaction (all or nothing). */
    public static void execute(Connection c, List<Stmt> stmts) throws Exception {
        boolean auto = true;
        try {
            auto = c.getAutoCommit();
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:770", ignored); }
        try {
            c.setAutoCommit(false);
            for (Stmt st : stmts) {
                PreparedStatement ps = null;
                try {
                    ps = c.prepareStatement(st.sql);
                    for (int i = 0; i < st.binds.size(); i++) {
                        Object b = st.binds.get(i);
                        if (b instanceof Long) ps.setLong(i + 1, (Long) b);
                        else if (b instanceof Integer) ps.setInt(i + 1, (Integer) b);
                        else if (b instanceof BigDecimal) ps.setBigDecimal(i + 1, (BigDecimal) b);
                        else if (b instanceof Double) ps.setDouble(i + 1, (Double) b);
                        else ps.setString(i + 1, b == null ? null : String.valueOf(b));
                    }
                    ps.executeUpdate();
                } finally {
                    closeQuiet(ps);
                }
            }
            c.commit();
        } catch (Exception e) {
            try {
                c.rollback();
            } catch (Exception ignored) { Diag.ignored("WarehouseWriter:793", ignored); }
            throw e;
        } finally {
            try {
                c.setAutoCommit(auto);
            } catch (Exception ignored) { Diag.ignored("WarehouseWriter:798", ignored); }
        }
    }

    public static JSONArray handlog(Context c) {
        try {
            return new JSONArray(prefs(c).getString("handlog", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    /**
     * Office completion (Takmil): write unit prices + line sums onto an
     * already-posted pre-invoice, then refresh its header totals. Column
     * names are resolved live by pattern; anything unmapped is reported in
     * warnings and skipped (never guessed). Lines carry shka/qty/price.
     *
     * @return document total posted.
     */
    public static double completePrices(Connection c, String hTable, String lTable,
            String noCol, long docNo, JSONArray lines, List<String> warnings) throws Exception {
        return completePricesExact(c, hTable, lTable, noCol, docNo, lines, warnings).doubleValue();
    }

    /** Validate line and header amounts before the first header/line insert. */
    public static BigDecimal validateCompletePricesExact(Connection c, String hTable,
            String lTable, JSONArray lines) throws Exception {
        List<Col> lineShape = shape(c, lTable);
        List<Col> headerShape = shape(c, hTable);
        if (lineShape.isEmpty() || headerShape.isEmpty())
            throw new Exception("جدول سند در دسترس نیست");
        String priceName = matchCol(lineShape, "vahprice", "VAHPRICE", "fi", "FI", "price",
                "buyprice", "BUY_PRICE", "narkh", "gheymat", "unitprice", "vahadprice");
        String sumName = matchCol(lineShape, "linesum", "LINESUM", "sum", "mablagh", "jam",
                "total", "linetotal");
        if (priceName == null && sumName == null)
            throw new Exception("ستون مبلغ در اقلام این دیتابیس شناخته نشد");
        Col priceMetadata = column(lineShape, priceName);
        Col sumMetadata = column(lineShape, sumName);
        BigDecimal total = BigDecimal.ZERO;
        JSONArray sourceLines = lines == null ? new JSONArray() : lines;
        for (int i = 0; i < sourceLines.length(); i++) {
            JSONObject line = sourceLines.optJSONObject(i);
            if (line == null) continue;
            BigDecimal qty = decimalInput(line.optString(L_QTY, "0"));
            BigDecimal price = decimalInput(line.optString(L_PRICE, "0"));
            BigDecimal sum = qty.multiply(price);
            if (priceName != null) requireSqlAmountFits(priceMetadata, price);
            if (sumName != null) requireSqlAmountFits(sumMetadata, sum);
            total = total.add(sum);
        }
        List<Col> totalColumns = headerTotalColumns(headerShape);
        if (!totalColumns.isEmpty()) {
            boolean fitsAtLeastOne = false;
            for (Col column : totalColumns) {
                if (fitsSqlAmount(total, column.type, column.precision, column.scale)) {
                    fitsAtLeastOne = true;
                    break;
                }
            }
            if (!fitsAtLeastOne)
                throw new Exception("جمع کل از ظرفیت یا دقت ستون‌های مبلغ سربرگ بیشتر است؛ پیش‌نویس ثبت نشد");
        }
        return total;
    }

    /** Exact decimal implementation; the double-returning method remains for compatibility. */
    public static BigDecimal completePricesExact(Connection c, String hTable, String lTable,
            String noCol, long docNo, JSONArray lines, List<String> warnings) throws Exception {
        List<String> notes = warnings == null ? new ArrayList<>() : warnings;
        List<Col> lShape = shape(c, lTable);
        List<Col> hShape = shape(c, hTable);
        if (lShape.isEmpty() || hShape.isEmpty())
            throw new Exception("جدول سند در دسترس نیست");
        String shkaCol = matchCol(lShape, "shka", "SHKA", "kala", "kala_rdf");
        String lineIdCol = matchCol(lShape, "rdf");
        Col lineIdMetadata = column(lShape, lineIdCol);
        String priceCol = matchCol(lShape, "vahprice", "VAHPRICE", "fi", "FI", "price",
                "buyprice", "BUY_PRICE", "narkh", "gheymat", "unitprice", "vahadprice");
        String sumCol = matchCol(lShape, "linesum", "LINESUM", "sum", "mablagh", "jam",
                "total", "linetotal");
        if (shkaCol == null)
            throw new Exception("ستون کالای اقلام شناخته نشد");
        if (priceCol == null && sumCol == null)
            throw new Exception("ستون مبلغ در اقلام این دیتابیس شناخته نشد");
        if (priceCol == null) notes.add("ستون فی واحد یافت نشد؛ فقط جمع سطرها ثبت شد");
        if (sumCol == null) notes.add("ستون جمع سطر یافت نشد؛ فقط فی واحد ثبت شد");

        Col priceMetadata = column(lShape, priceCol);
        Col sumMetadata = column(lShape, sumCol);
        List<JSONObject> rows = new ArrayList<>();
        List<BigDecimal[]> rowAmounts = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        JSONArray sourceLines = lines == null ? new JSONArray() : lines;
        // Validate every value before the first UPDATE, so a precision error cannot leave
        // a partially completed invoice behind.
        for (int i = 0; i < sourceLines.length(); i++) {
            JSONObject line = sourceLines.optJSONObject(i);
            if (line == null) continue;
            BigDecimal qty = decimalInput(line.optString(L_QTY, "0"));
            BigDecimal price = decimalInput(line.optString(L_PRICE, "0"));
            BigDecimal sum = qty.multiply(price);
            if (priceCol != null) requireSqlAmountFits(priceMetadata, price);
            if (sumCol != null) requireSqlAmountFits(sumMetadata, sum);
            rows.add(line);
            rowAmounts.add(new BigDecimal[]{price, sum});
            total = total.add(sum);
        }

        List<Col> headerTotals = new ArrayList<>();
        for (Col metadata : headerTotalColumns(hShape)) {
            if (fitsSqlAmount(total, metadata.type, metadata.precision, metadata.scale)) {
                headerTotals.add(metadata);
            } else {
                notes.add("جمع کل در ستون «" + metadata.name
                        + "» از ظرفیت یا دقت دقیق آن بیشتر است؛ این ستون به‌روزرسانی نشد");
            }
        }

        for (int i = 0; i < rows.size(); i++) {
            JSONObject line = rows.get(i);
            BigDecimal[] amounts = rowAmounts.get(i);
            BigDecimal price = amounts[0];
            BigDecimal sum = amounts[1];
            StringBuilder assignments = new StringBuilder();
            if (priceCol != null)
                assignments.append("[").append(priceCol.replace("]", "]]")).append("]=?");
            if (sumCol != null) {
                if (assignments.length() > 0) assignments.append(", ");
                assignments.append("[").append(sumCol.replace("]", "]]")).append("]=?");
            }
            PreparedStatement ps = null;
            try {
                String postedRdf = line.optString("_postedRdf", "").trim();
                boolean updateByRowId = lineIdMetadata != null && lineIdMetadata.pk
                        && !lineIdMetadata.identity && !postedRdf.isEmpty();
                String whereColumn = updateByRowId ? lineIdCol : shkaCol;
                ps = c.prepareStatement("UPDATE dbo.[" + lTable.replace("]", "]]") + "] SET "
                        + assignments + " WHERE [" + noCol.replace("]", "]]") + "]=? AND ["
                        + whereColumn.replace("]", "]]") + "]=?");
                int parameter = 1;
                if (priceCol != null) ps.setBigDecimal(parameter++, price);
                if (sumCol != null) ps.setBigDecimal(parameter++, sum);
                ps.setLong(parameter++, docNo);
                if (updateByRowId) {
                    ps.setLong(parameter, Long.parseLong(postedRdf));
                } else {
                    try {
                        ps.setLong(parameter, Long.parseLong(Money.en(line.optString(L_SHKA, "0")).trim()));
                    } catch (Exception invalidId) {
                        ps.setString(parameter, line.optString(L_SHKA, ""));
                    }
                }
                ps.executeUpdate();
            } finally {
                closeQuiet(ps);
            }
        }

        int posted = 0;
        for (Col headerColumn : headerTotals) {
            PreparedStatement ps = null;
            try {
                ps = c.prepareStatement("UPDATE dbo.[" + hTable.replace("]", "]]")
                        + "] SET [" + headerColumn.name.replace("]", "]]") + "]=? WHERE ["
                        + noCol.replace("]", "]]") + "]=?");
                ps.setBigDecimal(1, total);
                ps.setLong(2, docNo);
                ps.executeUpdate();
                posted++;
            } catch (Exception failed) {
                Diag.ignored("WarehouseWriter:completePricesHeader", failed);
                notes.add("جمع سربرگ در ستون «" + headerColumn.name + "» ثبت نشد");
            } finally {
                closeQuiet(ps);
            }
        }
        if (posted == 0) notes.add("ستون جمع سربرگ یافت نشد یا قابل به‌روزرسانی نبود");
        notes.add(0, "جمع سند: " + Money.number(total));
        return total;
    }

    /** Human-readable SQL with binds inlined (dry-run display). Never executed. */
    public static String describe(List<Stmt> stmts) {
        StringBuilder b = new StringBuilder();
        for (Stmt st : stmts) {
            String sql = st.sql;
            for (Object bind : st.binds) {
                String v;
                if (bind instanceof Number) v = String.valueOf(bind);
                else v = "N'" + String.valueOf(bind).replace("'", "''") + "'";
                sql = sql.replaceFirst("\\?", java.util.regex.Matcher.quoteReplacement(v));
            }
            b.append(sql).append(";\n\n");
        }
        return b.toString();
    }

    private static void closeQuiet(Object o) {
        try {
            if (o instanceof ResultSet) ((ResultSet) o).close();
            else if (o instanceof java.sql.Statement) ((java.sql.Statement) o).close();
        } catch (Exception ignored) { Diag.ignored("WarehouseWriter:925", ignored); }
    }
}
