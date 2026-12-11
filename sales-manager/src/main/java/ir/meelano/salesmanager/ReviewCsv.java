package ir.meelano.salesmanager;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** Diagnostic snapshot export. All database text cells are prefixed as spreadsheet text. */
final class ReviewCsv {
    private static final int MAX_SIZE = 8 * 1024 * 1024;
    private ReviewCsv() { }
    static byte[] encode(long id, DecisionSnapshotParser.Snapshot snapshot) {
        if (id <= 0 || snapshot == null || snapshot.header.isEmpty()) throw new IllegalArgumentException("Invalid snapshot");
        StringBuilder out = new StringBuilder("\uFEFFشماره پیش‌فاکتور,بخش,شماره قلم,نام ستون,مقدار NULL,مقدار\r\n");
        appendRows(out, id, "سربرگ", 0, snapshot.header);
        for (int i = 0; i < snapshot.items.size(); i++) appendRows(out, id, "قلم", i + 1, snapshot.items.get(i));
        byte[] bytes = out.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_SIZE) throw new IllegalArgumentException("Export exceeds size limit");
        return bytes;
    }
    private static void appendRows(StringBuilder out, long id, String section, int index, List<DecisionSnapshotParser.Field> fields) {
        if (fields == null || fields.isEmpty()) throw new IllegalArgumentException("Invalid fields");
        for (DecisionSnapshotParser.Field f : fields) {
            if (f == null || f.name == null || f.name.isEmpty() || (f.isNull != (f.value == null)))
                throw new IllegalArgumentException("Invalid field");
            out.append(id).append(',').append(section).append(',').append(index == 0 ? "" : Integer.toString(index)).append(',');
            textCell(out, f.name); out.append(',').append(f.isNull ? "بله" : "خیر").append(',');
            if (f.isNull) out.append("\"\""); else textCell(out, f.value);
            out.append("\r\n");
            if (out.length() > MAX_SIZE) throw new IllegalArgumentException("Export exceeds size limit");
        }
    }
    private static void textCell(StringBuilder out, String value) {
        out.append("\"'");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '"') out.append('"');
            out.append(c);
            if (out.length() > MAX_SIZE) throw new IllegalArgumentException("Export exceeds size limit");
        }
        out.append('"');
    }
}
