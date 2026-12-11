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

public class ManagerAccessCheckTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler h) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, h);
    }
    private ManagerAccessCheck checker(int rows, int version, boolean isNull, List<String> closed) {
        int[] i = {0};
        ResultSet result = proxy(ResultSet.class, (p, m, a) -> {
            switch (m.getName()) {
                case "next": return i[0]++ < rows;
                case "getInt": assertEquals("contract_version", a[0]); return version;
                case "wasNull": return isNull;
                case "close": closed.add("rows"); return null;
                default: throw new AssertionError(m.getName());
            }
        });
        CallableStatement statement = proxy(CallableStatement.class, (p, m, a) -> {
            switch (m.getName()) {
                case "setQueryTimeout": assertEquals(15, a[0]); return null;
                case "executeQuery": return result;
                case "close": closed.add("statement"); return null;
                default: throw new AssertionError(m.getName());
            }
        });
        Connection connection = proxy(Connection.class, (p, m, a) -> {
            if (m.getName().equals("prepareCall")) { assertEquals("{call meelano_sales_manager.check_access}", a[0]); return statement; }
            if (m.getName().equals("close")) { closed.add("connection"); return null; }
            throw new AssertionError(m.getName());
        });
        return new ManagerAccessCheck(() -> connection);
    }
    @Test public void validResultClosesResources() throws Exception {
        List<String> closed = new ArrayList<>(); checker(1, 1, false, closed).verify();
        assertEquals(java.util.Arrays.asList("rows", "statement", "connection"), closed);
    }
    @Test public void invalidResultsFailClosed() {
        for (int[] values : new int[][]{{0,1,0},{2,1,0},{1,0,0},{1,1,1}}) {
            List<String> closed = new ArrayList<>();
            assertThrows(SQLException.class, () -> checker(values[0], values[1], values[2] == 1, closed).verify());
            assertEquals(java.util.Arrays.asList("rows", "statement", "connection"), closed);
        }
        assertThrows(SQLException.class, () -> new ManagerAccessCheck(() -> { throw new SQLException("denied"); }).verify());
    }
}
