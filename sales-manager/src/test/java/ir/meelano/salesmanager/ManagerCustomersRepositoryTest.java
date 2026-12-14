package ir.meelano.salesmanager;

import org.junit.Test;
import java.lang.reflect.Proxy;
import java.sql.PreparedStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class ManagerCustomersRepositoryTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler h) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, h);
    }
    @Test public void readsDirectQueryAndClosesResources() throws Exception {
        List<String> events = new ArrayList<>(); boolean[] first = {true};
        ResultSet rows = proxy(ResultSet.class, (p, m, a) -> {
            switch (m.getName()) {
                case "next": boolean more = first[0]; first[0] = false; return more;
                case "getLong": return 23L;
                case "getString":
                    if ("MONAME".equals(a[0])) return "مشتری نمونه";
                    if ("code".equals(a[0])) return "ABC";
                    if ("active".equals(a[0])) return null;
                    throw new AssertionError(a[0]);
                case "close": events.add("rows"); return null;
                default: throw new AssertionError(m.getName());
            }
        });
        PreparedStatement st = proxy(PreparedStatement.class, (p, m, a) -> {
            if (m.getName().equals("setQueryTimeout")) { assertEquals(15, a[0]); return null; }
            if (m.getName().equals("executeQuery")) return rows;
            if (m.getName().equals("close")) { events.add("statement"); return null; }
            throw new AssertionError(m.getName());
        });
        Connection c = proxy(Connection.class, (p, m, a) -> {
            if (m.getName().equals("prepareStatement")) { events.add((String) a[0]); return st; }
            if (m.getName().equals("close")) { events.add("connection"); return null; }
            throw new AssertionError(m.getName());
        });
        List<ManagerCustomersRepository.Customer> result = new ManagerCustomersRepository(() -> c).list();
        assertEquals(1, result.size()); assertEquals(23, result.get(0).id); assertEquals("مشتری نمونه", result.get(0).name);
        assertEquals("ABC", result.get(0).code); assertNull(result.get(0).active);
        assertEquals("SELECT TOP (200) SHMO, MONAME, code, active FROM dbo.CUSTOMERS ORDER BY SHMO", events.get(0));
        assertEquals("rows", events.get(1)); assertEquals("statement", events.get(2)); assertEquals("connection", events.get(3));
        try { result.clear(); fail(); } catch (UnsupportedOperationException expected) { }
    }
    @Test public void denialPropagatesAndIsNotAnEmptyList() throws Exception {
        ManagerCustomersRepository repo = new ManagerCustomersRepository(() -> { throw new SQLException("denied"); });
        try { repo.list(); fail(); } catch (SQLException expected) { assertEquals("denied", expected.getMessage()); }
    }
}
