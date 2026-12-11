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

public class ManagerAlertsRepositoryTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> t, java.lang.reflect.InvocationHandler h) {
        return (T) Proxy.newProxyInstance(t.getClassLoader(), new Class<?>[]{t}, h);
    }
    private ManagerAlertsRepository mock(long total, long pending, long revision, String nullColumn, List<String> events) {
        int[] index = {0}; String[] last = {""};
        ResultSet rows = proxy(ResultSet.class, (p, m, a) -> {
            switch (m.getName()) {
                case "next": return index[0]++ == 0;
                case "getLong":
                    last[0] = (String)a[0];
                    if ("total_count".equals(last[0])) return total;
                    if ("pending_count".equals(last[0])) return pending;
                    if ("revision_count".equals(last[0])) return revision;
                    throw new AssertionError(last[0]);
                case "wasNull": return last[0].equals(nullColumn);
                case "close": events.add("rows"); return null;
                default: throw new AssertionError(m.getName());
            }
        });
        CallableStatement st = proxy(CallableStatement.class, (p, m, a) -> {
            if (m.getName().equals("executeQuery")) return rows;
            if (m.getName().equals("close")) { events.add("statement"); return null; }
            throw new AssertionError(m.getName());
        });
        Connection c = proxy(Connection.class, (p, m, a) -> {
            if (m.getName().equals("prepareCall")) { events.add((String)a[0]); return st; }
            if (m.getName().equals("close")) { events.add("connection"); return null; }
            throw new AssertionError(m.getName());
        });
        return new ManagerAlertsRepository(() -> c);
    }
    @Test public void readsCountsAndClosesResources() throws Exception {
        List<String> events = new ArrayList<>(); ManagerAlertsRepository.Counts counts = mock(8, 3, 2, "", events).read();
        assertEquals(8L, counts.total); assertEquals(3L, counts.pending); assertEquals(2L, counts.revision);
        assertEquals("{call meelano_sales_manager.prefactor_alert_counts}", events.get(0));
        assertEquals("rows", events.get(1)); assertEquals("statement", events.get(2)); assertEquals("connection", events.get(3));
    }
    @Test public void emptyDatabaseIsNotAnError() throws Exception {
        assertEquals(0L, mock(0, 0, 0, "", new ArrayList<>()).read().pending);
    }
    @Test public void invalidAndNullCountsFailClosed() throws Exception {
        List<String> events = new ArrayList<>();
        try { mock(2, 2, 1, "", events).read(); fail(); } catch (SQLException expected) { }
        assertTrue(events.contains("rows")); assertTrue(events.contains("statement")); assertTrue(events.contains("connection"));
        try { mock(0, 0, 0, "pending_count", new ArrayList<>()).read(); fail(); } catch (SQLException expected) { }
        try { mock(2, -1, 0, "", new ArrayList<>()).read(); fail(); } catch (SQLException expected) { }
        try { mock(Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE, "", new ArrayList<>()).read(); fail(); } catch (SQLException expected) { }
    }
    @Test public void accessDeniedIsNotZero() throws Exception {
        ManagerAlertsRepository repo = new ManagerAlertsRepository(() -> { throw new SQLException("denied"); });
        try { repo.read(); fail(); } catch (SQLException expected) { assertEquals("denied", expected.getMessage()); }
    }
}
