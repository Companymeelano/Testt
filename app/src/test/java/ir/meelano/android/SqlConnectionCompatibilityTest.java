package ir.meelano.android;

import org.junit.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Regression coverage for the dialect wrapper shared by saved-profile and fallback connections. */
public class SqlConnectionCompatibilityTest {
    @Test public void featureCacheIsScopedToTheDatabaseCompatibilityLevel() {
        String main = SqlConnectionConfig.dialectCacheKey("SQL.EXAMPLE", 1433, "MainDb");
        assertEquals(main, SqlConnectionConfig.dialectCacheKey("sql.example", 1433, "maindb"));
        String ipv6 = SqlConnectionConfig.dialectCacheKey("[2001:DB8::12]", 1433, "MainDb");
        assertEquals(ipv6, SqlConnectionConfig.dialectCacheKey("2001:db8::12", 1433, "maindb"));
        assertFalse(main.equals(SqlConnectionConfig.dialectCacheKey("sql.example", 1433, "ArchiveDb")));
    }

    @Test public void detectedLegacyServerRewritesPreparedQueriesOnTheSharedConnectionPath() throws Exception {
        AtomicReference<String> preparedSql = new AtomicReference<>();
        Connection raw = legacyServerConnection(preparedSql);
        String database = "legacy_probe_" + System.nanoTime();

        try (Connection compatible = SqlConnectionConfig.withLegacyCompatibility(
                raw, "sql.example", 1433, database)) {
            try (PreparedStatement ignored = compatible.prepareStatement("SELECT TRY_CONVERT(int,N'bad')")) { }
            String converted = preparedSql.get();
            assertFalse("TRY_CONVERT must not reach SQL Server 2008", converted.contains("TRY_CONVERT"));
            assertTrue("invalid-value behavior should be guarded with ISNUMERIC", converted.contains("ISNUMERIC"));

            try (PreparedStatement ignored = compatible.prepareStatement("SELECT TRIM(N' x ')")) { }
            assertTrue("TRIM must be rewritten for SQL Server versions before 2017",
                    preparedSql.get().contains("LTRIM(RTRIM("));
        }
    }

    private static Connection legacyServerConnection(AtomicReference<String> preparedSql) {
        return proxy(Connection.class, (proxy, method, args) -> {
            if ("createStatement".equals(method.getName())) {
                return proxy(Statement.class, (statement, statementMethod, statementArgs) -> {
                    if ("execute".equals(statementMethod.getName()) && statementArgs != null
                            && statementArgs.length > 0 && statementArgs[0] instanceof String) {
                        String sql = (String) statementArgs[0];
                        if (sql.contains("TRY_CONVERT") || sql.contains("TRIM("))
                            throw new SQLException("Function is not a recognized built-in function name", "42000", 195);
                    }
                    return defaultValue(statementMethod.getReturnType());
                });
            }
            if ("prepareStatement".equals(method.getName()) && args != null && args.length > 0) {
                preparedSql.set((String) args[0]);
                return proxy(PreparedStatement.class, (statement, statementMethod, statementArgs) ->
                        defaultValue(statementMethod.getReturnType()));
            }
            return defaultValue(method.getReturnType());
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive() || type == Void.TYPE) return null;
        if (type == Boolean.TYPE) return false;
        if (type == Character.TYPE) return '\0';
        if (type == Byte.TYPE) return (byte) 0;
        if (type == Short.TYPE) return (short) 0;
        if (type == Integer.TYPE) return 0;
        if (type == Long.TYPE) return 0L;
        if (type == Float.TYPE) return 0f;
        if (type == Double.TYPE) return 0d;
        return null;
    }
}
