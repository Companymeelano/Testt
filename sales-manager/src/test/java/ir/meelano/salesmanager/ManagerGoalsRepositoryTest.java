package ir.meelano.salesmanager;

import org.junit.Test;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class ManagerGoalsRepositoryTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }
    private ManagerGoalsRepository mock(long id, boolean nullId, List<String> events) {
        boolean[] first = {true};
        ResultSet rows = proxy(ResultSet.class, (p, m, a) -> {
            switch (m.getName()) {
                case "next": boolean value = first[0]; first[0] = false; return value;
                case "getLong": assertEquals("rdf", a[0]); return id;
                case "wasNull": return nullId;
                case "getString": return "vis_name".equals(a[0]) ? "ویزیتور نمونه" : null;
                case "getBigDecimal": return "mab".equals(a[0]) ? new BigDecimal("987654321234.1250") : null;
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
        return new ManagerGoalsRepository(() -> conn);
    }
    @Test public void retainsExactAndUnknownValuesAndClosesResources() throws Exception {
        List<String> events = new ArrayList<>(); List<ManagerGoalsRepository.Goal> goals = mock(7, false, events).list();
        assertEquals(1, goals.size()); assertEquals(7L, goals.get(0).id); assertEquals("ویزیتور نمونه", goals.get(0).visitorName);
        assertEquals(new BigDecimal("987654321234.1250"), goals.get(0).amount); assertNull(goals.get(0).quantity); assertNull(goals.get(0).path);
        assertEquals("{call meelano_sales_manager.visitor_goals}", events.get(0));
        assertEquals("rows", events.get(1)); assertEquals("statement", events.get(2)); assertEquals("connection", events.get(3));
        try { goals.clear(); fail(); } catch (UnsupportedOperationException expected) { }
    }
    @Test public void invalidIdFailsAndCloses() throws Exception {
        List<String> events = new ArrayList<>();
        try { mock(0, true, events).list(); fail(); } catch (SQLException expected) { }
        assertTrue(events.contains("rows")); assertTrue(events.contains("statement")); assertTrue(events.contains("connection"));
    }
    @Test public void accessDeniedIsNotAnEmptyResult() throws Exception {
        ManagerGoalsRepository repo = new ManagerGoalsRepository(() -> { throw new SQLException("denied"); });
        try { repo.list(); fail(); } catch (SQLException expected) { assertEquals("denied", expected.getMessage()); }
    }
}
