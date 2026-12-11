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

public class ManagerVisitsRepositoryTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }
    private ManagerVisitsRepository mock(long id, boolean nullId, List<String> events) {
        boolean[] first = {true};
        ResultSet rows = proxy(ResultSet.class, (p, m, a) -> {
            switch (m.getName()) {
                case "next": boolean value = first[0]; first[0] = false; return value;
                case "getLong": assertEquals("id", a[0]); return id;
                case "wasNull": return nullId;
                case "getString":
                    String column = (String) a[0];
                    if (column.equals("visitor_username") || column.equals("customer_name") || column.equals("result") || column.equals("created_at")) return column;
                    throw new AssertionError("Unexpected column: " + column);
                case "close": events.add("rows"); return null;
                default: throw new AssertionError(m.getName());
            }
        });
        CallableStatement statement = proxy(CallableStatement.class, (p, m, a) -> {
            if (m.getName().equals("executeQuery")) return rows;
            if (m.getName().equals("close")) { events.add("statement"); return null; }
            throw new AssertionError(m.getName());
        });
        Connection connection = proxy(Connection.class, (p, m, a) -> {
            if (m.getName().equals("prepareCall")) { events.add((String)a[0]); return statement; }
            if (m.getName().equals("close")) { events.add("connection"); return null; }
            throw new AssertionError(m.getName());
        });
        return new ManagerVisitsRepository(() -> connection);
    }
    @Test public void readsOnlyContractAndClosesResources() throws Exception {
        List<String> events = new ArrayList<>();
        List<ManagerVisitsRepository.Visit> visits = mock(7, false, events).list();
        assertEquals(1, visits.size()); assertEquals(7L, visits.get(0).id);
        assertEquals("customer_name", visits.get(0).customer); assertEquals("result", visits.get(0).result);
        assertEquals("{call meelano_sales_manager.recent_visits}", events.get(0));
        assertEquals("rows", events.get(1)); assertEquals("statement", events.get(2)); assertEquals("connection", events.get(3));
        try { visits.clear(); fail(); } catch (UnsupportedOperationException expected) { }
    }
    @Test public void invalidIdsAreRejectedAndResourcesClose() throws Exception {
        List<String> events = new ArrayList<>();
        try { mock(0, true, events).list(); fail(); } catch (SQLException expected) { }
        assertTrue(events.contains("rows")); assertTrue(events.contains("statement")); assertTrue(events.contains("connection"));
    }
    @Test public void denialIsNotAnEmptyResult() throws Exception {
        ManagerVisitsRepository repo = new ManagerVisitsRepository(() -> { throw new SQLException("denied"); });
        try { repo.list(); fail(); } catch (SQLException expected) { assertEquals("denied", expected.getMessage()); }
    }
}
