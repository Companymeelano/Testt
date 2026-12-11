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

public class ManagerVisitorsRepositoryTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler h) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, h);
    }
    @Test public void readsThroughContractAndClosesEveryResource() throws Exception {
        List<String> events = new ArrayList<>();
        boolean[] first = {true};
        ResultSet rows = proxy(ResultSet.class, (p, m, a) -> {
            switch (m.getName()) {
                case "next": boolean v = first[0]; first[0] = false; return v;
                case "getLong": return 17L;
                case "getString": return "vis_name".equals(a[0]) ? "کاربر نمونه" : null;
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
            if (m.getName().equals("prepareCall")) { events.add((String) a[0]); return st; }
            if (m.getName().equals("close")) { events.add("connection"); return null; }
            throw new AssertionError(m.getName());
        });
        List<ManagerVisitorsRepository.Visitor> visitors = new ManagerVisitorsRepository(() -> conn).list();
        assertEquals(1, visitors.size()); assertEquals(17, visitors.get(0).id);
        assertEquals("کاربر نمونه", visitors.get(0).name); assertNull(visitors.get(0).active);
        assertEquals("{call meelano_sales_manager.list_visitors}", events.get(0));
        assertEquals("rows", events.get(1)); assertEquals("statement", events.get(2)); assertEquals("connection", events.get(3));
        try { visitors.clear(); fail("returned list must be immutable"); } catch (UnsupportedOperationException expected) { }
    }
    @Test public void accessErrorsAreNotConvertedToEmptyResults() throws Exception {
        ManagerVisitorsRepository repo = new ManagerVisitorsRepository(() -> { throw new SQLException("denied"); });
        try { repo.list(); fail(); } catch (SQLException expected) { assertEquals("denied", expected.getMessage()); }
    }
}
