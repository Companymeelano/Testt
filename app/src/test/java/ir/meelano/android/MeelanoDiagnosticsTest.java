package ir.meelano.android;

import org.junit.Test;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MeelanoDiagnosticsTest {
    @Test public void tableProbesAreReadOnlyAndCoverMajorDataAreas() {
        List<MeelanoDiagnostics.TableCheck> checks = MeelanoDiagnostics.tableChecks();
        assertEquals(65, checks.size());
        boolean sales = false, customers = false, attendance = false, delivery = false, chat = false;
        for (MeelanoDiagnostics.TableCheck check : checks) {
            String sql = check.statement().toUpperCase();
            assertTrue(sql.startsWith("SELECT TOP (0) * FROM DBO."));
            assertFalse(sql.contains("INSERT "));
            assertFalse(sql.contains("UPDATE "));
            assertFalse(sql.contains("DELETE "));
            if (check.section.contains("فروش")) sales = true;
            if (check.section.contains("مشتریان")) customers = true;
            if (check.section.contains("حضور")) attendance = true;
            if (check.section.contains("تحویل")) delivery = true;
            if (check.section.contains("گفتگو")) chat = true;
        }
        assertTrue(sales);
        assertTrue(customers);
        assertTrue(attendance);
        assertTrue(delivery);
        assertTrue(chat);
    }

    @Test public void reportHasDetailedResultsButNeverCopiesRawJdbcMessage() {
        List<MeelanoDiagnostics.Result> results = new ArrayList<>();
        results.add(MeelanoDiagnostics.passed("sql.ok", "پایگاه داده", "SELECT 1", 17, "پاسخ دریافت شد."));
        SQLException secretBearing = new SQLException("password=needle-secret; server=private.internal", "42S02", 208);
        results.add(MeelanoDiagnostics.failed("sql.table", "فروش", "dbo.sailfact", MeelanoDiagnostics.FAIL, 82, secretBearing));

        String report = MeelanoDiagnostics.report("2026/12/19 10:20", "7.0.7", 36, "unified", results);
        assertTrue(report.contains("[PASS]"));
        assertTrue(report.contains("[FAIL]"));
        assertTrue(report.contains("82 ms"));
        assertTrue(report.contains("SQLState=42S02"));
        assertTrue(report.contains("کد=208"));
        assertFalse(report.contains("password=needle-secret"));
        assertFalse(report.contains("private.internal"));
        MainActivity.DbException wrapped = new MainActivity.DbException("connection refused: password=wrapped-secret; host=wrapped.internal");
        String safeWrapped = MeelanoDiagnostics.safeFailure(wrapped);
        assertTrue(safeWrapped.contains("TCP/SQL") || safeWrapped.contains("پیکربندی یا اتصال SQL"));
        assertFalse(safeWrapped.contains("wrapped-secret"));
        assertFalse(safeWrapped.contains("wrapped.internal"));
        MainActivity.DbException wrappedSql = new MainActivity.DbException(
                "SQL failure: account=private", new SQLException("server=private.internal; pwd=secret", "08001", 0));
        String safeCause = MeelanoDiagnostics.safeFailure(wrappedSql);
        assertTrue(safeCause.contains("SQLState=08001"));
        assertFalse(safeCause.contains("private.internal"));
        assertFalse(safeCause.contains("secret"));
        assertTrue(report.contains("نام میزبان/IP"));
    }

    @Test public void optionalFailuresCanBeDistinguishedFromRequiredFailures() {
        MeelanoDiagnostics.TableCheck required = find("sailfact");
        MeelanoDiagnostics.TableCheck optional = find("meelano_chat_messages");
        assertFalse(required.optional);
        assertTrue(optional.optional);
    }

    private MeelanoDiagnostics.TableCheck find(String table) {
        for (MeelanoDiagnostics.TableCheck check : MeelanoDiagnostics.tableChecks())
            if (table.equals(check.table)) return check;
        throw new AssertionError("missing diagnostic table " + table);
    }
}
