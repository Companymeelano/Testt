package ir.meelano.salesmanager;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReviewCsvTest {
    private DecisionSnapshotParser.Field field(String name, String value) {
        return new DecisionSnapshotParser.Field(name, value, value == null);
    }
    @Test public void exportsAllRowsAsTextAndDistinguishesNullAndEmpty() {
        DecisionSnapshotParser.Snapshot snap = new DecisionSnapshotParser.Snapshot(
                Arrays.asList(field("id", "42"), field("formula", "=1+1"), field("unknown", null), field("empty", "")),
                Arrays.asList(Arrays.asList(field("name", "\t+CMD,\"x\"\r\nخط دوم")),
                        Arrays.asList(field("name", "کالا"))));
        String csv = new String(ReviewCsv.encode(42, snap), StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFFشماره پیش‌فاکتور"));
        assertTrue(csv.contains("42,سربرگ,,\"'formula\",خیر,\"'=1+1\"\r\n"));
        assertTrue(csv.contains("\"'unknown\",بله,\"\"\r\n"));
        assertTrue(csv.contains("\"'empty\",خیر,\"'\"\r\n"));
        assertTrue(csv.contains("42,قلم,1,\"'name\",خیر,\"'\t+CMD,\"\"x\"\"\r\nخط دوم\"\r\n"));
        assertTrue(csv.contains("42,قلم,2,\"'name\",خیر,\"'کالا\"\r\n"));
    }
    @Test public void rejectsInvalidAndOversizedOutput() {
        DecisionSnapshotParser.Snapshot empty = new DecisionSnapshotParser.Snapshot(Collections.emptyList(), Collections.emptyList());
        assertThrows(IllegalArgumentException.class, () -> ReviewCsv.encode(1, empty));
        assertThrows(IllegalArgumentException.class, () -> ReviewCsv.encode(0, empty));
        char[] large = new char[8 * 1024 * 1024]; Arrays.fill(large, 'x');
        DecisionSnapshotParser.Snapshot huge = new DecisionSnapshotParser.Snapshot(Arrays.asList(field("large", new String(large))), Collections.emptyList());
        assertThrows(IllegalArgumentException.class, () -> ReviewCsv.encode(1, huge));
    }
}
