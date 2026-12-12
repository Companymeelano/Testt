package ir.meelano.salesmanager;

import java.lang.reflect.Proxy;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class ManagerCustomerRequestsRepositoryTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> c, java.lang.reflect.InvocationHandler h) {
        return (T) Proxy.newProxyInstance(c.getClassLoader(), new Class<?>[]{c}, h);
    }
    private ManagerCustomerRequestsRepository mock(long[] ids, List<String> events) {
        int[] index = {-1};
        ResultSet rows = proxy(ResultSet.class, (p, m, a) -> {
            switch (m.getName()) {
                case "next": return ++index[0] < ids.length;
                case "getLong": assertEquals("id", a[0]); return ids[index[0]];
                case "wasNull": return false;
                case "getString":
                    String name = (String) a[0];
                    if (name.equals("visitor_username") || name.equals("visitor_name") || name.equals("customer_name") || name.equals("status") || name.equals("created_at")) return name;
                    throw new AssertionError("Unexpected sensitive column " + name);
                case "close": events.add("rows closed"); return null;
                default: throw new AssertionError(m.getName());
            }
        });
        CallableStatement statement = proxy(CallableStatement.class, (p, m, a) -> {
            switch (m.getName()) {
                case "setQueryTimeout": assertEquals(15, a[0]); return null;
                case "executeQuery": return rows;
                case "close": events.add("statement closed"); return null;
                default: throw new AssertionError(m.getName());
            }
        });
        Connection connection = proxy(Connection.class, (p, m, a) -> {
            if (m.getName().equals("prepareCall")) { events.add((String)a[0]); return statement; }
            if (m.getName().equals("close")) { events.add("connection closed"); return null; }
            throw new AssertionError(m.getName());
        });
        return new ManagerCustomerRequestsRepository(() -> connection);
    }
    @Test public void readsBoundedMinimalDataAndClosesResources() throws Exception {
        List<String> events = new ArrayList<>();
        List<ManagerCustomerRequestsRepository.Request> rows = mock(new long[]{20, 12}, events).list();
        assertEquals(2, rows.size()); assertEquals(20, rows.get(0).id); assertEquals("customer_name", rows.get(0).customerName);
        assertEquals("{call meelano_sales_manager.recent_customer_requests}", events.get(0));
        assertTrue(events.contains("rows closed")); assertTrue(events.contains("statement closed")); assertTrue(events.contains("connection closed"));
        assertThrows(UnsupportedOperationException.class, () -> rows.clear());
    }
    @Test public void invalidOrderSizeAndDeniedAccessFailClosed() {
        for (long[] ids : new long[][]{{0}, {1, 2}, {1, 1}})
            assertThrows(SQLException.class, () -> mock(ids, new ArrayList<>()).list());
        long[] many = new long[201]; for (int i = 0; i < many.length; i++) many[i] = 201 - i;
        assertThrows(SQLException.class, () -> mock(many, new ArrayList<>()).list());
        assertThrows(SQLException.class, () -> new ManagerCustomerRequestsRepository(() -> { throw new SQLException("denied"); }).list());
    }
}
