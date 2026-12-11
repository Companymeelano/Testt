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

public class ManagerMessagesRepositoryTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler h) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, h);
    }
    private ManagerMessagesRepository mock(String excerpt, boolean truncated, String nullColumn, List<String> events) {
        boolean[] first = {true}; String[] last = {""};
        ResultSet rows = proxy(ResultSet.class, (p, m, a) -> {
            switch (m.getName()) {
                case "next": boolean value = first[0]; first[0] = false; return value;
                case "getLong": last[0] = "id"; return 9L;
                case "wasNull": return last[0].equals(nullColumn);
                case "getBoolean": last[0] = (String)a[0]; return "pinned".equals(last[0]) || truncated;
                case "getString":
                    String col = (String)a[0];
                    if (col.equals("body_excerpt")) return excerpt;
                    if (col.equals("sender") || col.equals("display_name") || col.equals("kind") || col.equals("created_at")) return null;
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
        return new ManagerMessagesRepository(() -> conn);
    }
    @Test public void retainsFlagsAndClosesResources() throws Exception {
        List<String> events = new ArrayList<>(); List<ManagerMessagesRepository.Message> messages = mock("بخشی از متن", true, "", events).list();
        assertEquals(1, messages.size()); assertEquals(9L, messages.get(0).id); assertEquals("بخشی از متن", messages.get(0).excerpt);
        assertTrue(messages.get(0).truncated); assertTrue(messages.get(0).pinned); assertNull(messages.get(0).sender);
        assertEquals("{call meelano_sales_manager.recent_messages}", events.get(0));
        assertEquals("rows", events.get(1)); assertEquals("statement", events.get(2)); assertEquals("connection", events.get(3));
        try { messages.clear(); fail(); } catch (UnsupportedOperationException expected) { }
    }
    @Test public void unknownAndInconsistentFlagsFailAndClose() throws Exception {
        List<String> events = new ArrayList<>();
        try { mock(null, true, "", events).list(); fail(); } catch (SQLException expected) { }
        assertTrue(events.contains("rows")); assertTrue(events.contains("statement")); assertTrue(events.contains("connection"));
        try { mock("متن", false, "pinned", new ArrayList<>()).list(); fail(); } catch (SQLException expected) { }
        try { mock("متن", false, "truncated", new ArrayList<>()).list(); fail(); } catch (SQLException expected) { }
    }
    @Test public void accessDeniedIsNotAnEmptyResult() throws Exception {
        ManagerMessagesRepository repo = new ManagerMessagesRepository(() -> { throw new SQLException("denied"); });
        try { repo.list(); fail(); } catch (SQLException expected) { assertEquals("denied", expected.getMessage()); }
    }
}
