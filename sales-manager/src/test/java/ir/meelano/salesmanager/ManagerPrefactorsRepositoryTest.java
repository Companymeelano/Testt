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

public class ManagerPrefactorsRepositoryTest {
    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler h) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, h);
    }
    @Test public void callsOnlyContractAndClosesResources() throws Exception {
        List<String> events = new ArrayList<>();
        ResultSet rows = proxy(ResultSet.class, (p, m, a) -> {
            if (m.getName().equals("next")) return false;
            if (m.getName().equals("close")) { events.add("rows closed"); return null; }
            throw new AssertionError(m.getName());
        });
        CallableStatement statement = proxy(CallableStatement.class, (p, m, a) -> {
            if (m.getName().equals("executeQuery")) return rows;
            if (m.getName().equals("setLong")) { events.add("id=" + a[1]); return null; }
            if (m.getName().equals("close")) { events.add("statement closed"); return null; }
            throw new AssertionError(m.getName());
        });
        Connection connection = proxy(Connection.class, (p, m, a) -> {
            if (m.getName().equals("prepareCall")) { events.add((String) a[0]); return statement; }
            if (m.getName().equals("close")) { events.add("connection closed"); return null; }
            throw new AssertionError(m.getName());
        });
        ManagerPrefactorsRepository repo = new ManagerPrefactorsRepository(() -> connection);
        assertTrue(repo.list().isEmpty());
        assertEquals("{call meelano_sales_manager.list_prefactors}", events.get(0));
        assertEquals("rows closed", events.get(1)); assertEquals("statement closed", events.get(2)); assertEquals("connection closed", events.get(3));
        events.clear(); assertTrue(repo.items(42).isEmpty());
        assertEquals("{call meelano_sales_manager.prefactor_items(?)}", events.get(0)); assertEquals("id=42", events.get(1));
    }
    @Test public void errorsAreNotSwallowedAndInvalidIdsDoNotConnect() throws Exception {
        ManagerPrefactorsRepository repo = new ManagerPrefactorsRepository(() -> { throw new SQLException("access denied"); });
        try { repo.items(0); fail(); } catch (IllegalArgumentException expected) { }
        try { repo.list(); fail(); } catch (SQLException expected) { assertEquals("access denied", expected.getMessage()); }
    }
}
