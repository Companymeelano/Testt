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

public class ManagerRoutesRepositoryTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }
    private ManagerRoutesRepository mock(long id, boolean nullId, List<String> events) {
        boolean[] first = {true};
        ResultSet rows = proxy(ResultSet.class, (p, m, a) -> {
            switch (m.getName()) {
                case "next": boolean value = first[0]; first[0] = false; return value;
                case "getLong": assertEquals("ID", a[0]); return id;
                case "wasNull": return nullId;
                case "getString":
                    if ("Date_".equals(a[0])) return "1405/08/01";
                    if ("route_name".equals(a[0])) return "مسیر نمونه";
                    return null;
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
        return new ManagerRoutesRepository(() -> conn);
    }
    @Test public void keepsRawDateAndUnknownValuesAndClosesResources() throws Exception {
        List<String> events = new ArrayList<>(); List<ManagerRoutesRepository.Route> routes = mock(9, false, events).list();
        assertEquals(1, routes.size()); assertEquals(9L, routes.get(0).id); assertEquals("1405/08/01", routes.get(0).date);
        assertEquals("مسیر نمونه", routes.get(0).routeName); assertNull(routes.get(0).visitorName);
        assertEquals("{call meelano_sales_manager.route_assignments}", events.get(0));
        assertEquals("rows", events.get(1)); assertEquals("statement", events.get(2)); assertEquals("connection", events.get(3));
        try { routes.clear(); fail(); } catch (UnsupportedOperationException expected) { }
    }
    @Test public void invalidIdFailsAndCloses() throws Exception {
        List<String> events = new ArrayList<>();
        try { mock(0, true, events).list(); fail(); } catch (SQLException expected) { }
        assertTrue(events.contains("rows")); assertTrue(events.contains("statement")); assertTrue(events.contains("connection"));
    }
    @Test public void accessDeniedIsNotAnEmptyResult() throws Exception {
        ManagerRoutesRepository repo = new ManagerRoutesRepository(() -> { throw new SQLException("denied"); });
        try { repo.list(); fail(); } catch (SQLException expected) { assertEquals("denied", expected.getMessage()); }
    }
}
