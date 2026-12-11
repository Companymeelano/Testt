package ir.meelano.salesmanager;

import org.junit.Test;
import java.lang.reflect.Proxy;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class ManagerDayReportsRepositoryTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }
    private ManagerDayReportsRepository mock(String excerpt, boolean truncated, boolean nullFlag, List<String> events) {
        boolean[] first = {true}; String[] last = {""};
        ResultSet rows = proxy(ResultSet.class, (p, m, a) -> {
            switch (m.getName()) {
                case "next": boolean value = first[0]; first[0] = false; return value;
                case "getLong": last[0] = "id"; return 7L;
                case "wasNull": return "truncated".equals(last[0]) && nullFlag;
                case "getBoolean": last[0] = (String) a[0]; return truncated;
                case "getString":
                    String col = (String) a[0];
                    if (col.equals("report_excerpt")) return excerpt;
                    if (col.equals("visitor_username") || col.equals("visitor_id") || col.equals("created_at")) return null;
                    throw new AssertionError("Unexpected column: " + col);
                case "close": events.add("rows"); return null;
                default: throw new AssertionError(m.getName());
            }
        });
        CallableStatement st = proxy(CallableStatement.class, (p, m, a) -> {
            if (m.getName().equals("executeQuery")) return rows;
            if (m.getName().equals("close")) { events.add("statement"); return null; }
            throw new AssertionError(m.getName());
        });
        Connection conn = proxy(Connection.class, (p, m, a) -> {
            if (m.getName().equals("prepareCall")) { events.add((String)a[0]); return st; }
            if (m.getName().equals("close")) { events.add("connection"); return null; }
            throw new AssertionError(m.getName());
        });
        return new ManagerDayReportsRepository(() -> conn);
    }
    @Test public void retainsTruncationAndClosesResources() throws Exception {
        List<String> events = new ArrayList<>(); List<ManagerDayReportsRepository.Report> reports = mock("بخشی از متن", true, false, events).list();
        assertEquals(1, reports.size()); assertEquals(7L, reports.get(0).id); assertEquals("بخشی از متن", reports.get(0).excerpt);
        assertTrue(reports.get(0).truncated); assertNull(reports.get(0).visitor);
        assertEquals("{call meelano_sales_manager.recent_day_reports}", events.get(0));
        assertEquals("rows", events.get(1)); assertEquals("statement", events.get(2)); assertEquals("connection", events.get(3));
        try { reports.clear(); fail(); } catch (UnsupportedOperationException expected) { }
    }
    @Test public void nullTextIsNotReplacedWithEmptyText() throws Exception {
        ManagerDayReportsRepository.Report report = mock(null, false, false, new ArrayList<>()).list().get(0);
        assertNull(report.excerpt); assertFalse(report.truncated);
    }
    @Test public void invalidFlagsFailAndClose() throws Exception {
        List<String> events = new ArrayList<>();
        try { mock(null, true, false, events).list(); fail(); } catch (SQLException expected) { }
        assertTrue(events.contains("rows")); assertTrue(events.contains("statement")); assertTrue(events.contains("connection"));
        try { mock("متن", false, true, new ArrayList<>()).list(); fail(); } catch (SQLException expected) { }
    }
    @Test public void accessDeniedIsNotAnEmptyResult() throws Exception {
        ManagerDayReportsRepository repo = new ManagerDayReportsRepository(() -> { throw new SQLException("denied"); });
        try { repo.list(); fail(); } catch (SQLException expected) { assertEquals("denied", expected.getMessage()); }
    }
}
