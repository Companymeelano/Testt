package ir.meelano.salesmanager;

import org.junit.Test;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import static org.junit.Assert.*;

public class SqlConnectionCheckTest {
    @Test public void verifiesWithoutCallingUnsupportedIsValid() throws Exception {
        final boolean[] state = new boolean[3];
        Statement statement = (Statement) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{Statement.class}, (p, method, args) -> {
            switch (method.getName()) {
                case "setQueryTimeout": assertEquals(8, args[0]); state[0] = true; return null;
                case "execute": assertEquals("SELECT 1", args[0]); state[1] = true; return true;
                case "close": state[2] = true; return null;
                default: throw new AssertionError("Unexpected statement method: " + method.getName());
            }
        });
        Connection connection = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{Connection.class}, (p, method, args) -> {
            if (method.getName().equals("isValid")) throw new AbstractMethodError();
            if (method.getName().equals("createStatement")) return statement;
            throw new AssertionError("Unexpected connection method: " + method.getName());
        });
        SqlConnectionCheck.verify(connection);
        assertTrue(state[0] && state[1] && state[2]);
    }

    @Test public void closesStatementWhenQueryFails() {
        final boolean[] closed = {false};
        Statement statement = (Statement) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{Statement.class}, (p, method, args) -> {
            if (method.getName().equals("setQueryTimeout")) return null;
            if (method.getName().equals("execute")) throw new SQLException("test failure");
            if (method.getName().equals("close")) { closed[0] = true; return null; }
            throw new AssertionError(method.getName());
        });
        Connection connection = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{Connection.class}, (p, method, args) -> {
            if (method.getName().equals("createStatement")) return statement;
            throw new AssertionError(method.getName());
        });
        assertThrows(SQLException.class, () -> SqlConnectionCheck.verify(connection));
        assertTrue(closed[0]);
    }
}
