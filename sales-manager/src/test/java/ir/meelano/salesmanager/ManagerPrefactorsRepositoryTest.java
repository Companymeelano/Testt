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

public class ManagerPrefactorsRepositoryTest {
    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler h) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, h);
    }
    @Test public void directReadQueriesCloseResources() throws Exception {
        List<String> events = new ArrayList<>();
        ResultSet rows = proxy(ResultSet.class, (p, m, a) -> {
            if (m.getName().equals("next")) return false;
            if (m.getName().equals("close")) { events.add("rows closed"); return null; }
            throw new AssertionError(m.getName());
        });
        PreparedStatement statement = proxy(PreparedStatement.class, (p, m, a) -> {
            if (m.getName().equals("setQueryTimeout")) { assertEquals(15, a[0]); return null; }
            if (m.getName().equals("executeQuery")) return rows;
            if (m.getName().equals("setLong")) { events.add("id=" + a[1]); return null; }
            if (m.getName().equals("close")) { events.add("statement closed"); return null; }
            throw new AssertionError(m.getName());
        });
        Connection connection = proxy(Connection.class, (p, m, a) -> {
            if (m.getName().equals("prepareStatement")) { events.add((String) a[0]); return statement; }
            if (m.getName().equals("close")) { events.add("connection closed"); return null; }
            throw new AssertionError(m.getName());
        });
        ManagerPrefactorsRepository repo = new ManagerPrefactorsRepository(() -> connection);
        assertTrue(repo.list().isEmpty());
        assertEquals(ManagerPrefactorsRepository.LIST_SQL, events.get(0));
        assertEquals("rows closed", events.get(1)); assertEquals("statement closed", events.get(2)); assertEquals("connection closed", events.get(3));
        events.clear(); assertTrue(repo.items(42).isEmpty());
        assertEquals(ManagerPrefactorsRepository.ITEMS_SQL, events.get(0)); assertEquals("id=42", events.get(1));
    }
    @Test public void errorsAreNotSwallowedAndInvalidIdsDoNotConnect() throws Exception {
        ManagerPrefactorsRepository repo = new ManagerPrefactorsRepository(() -> { throw new SQLException("access denied"); });
        try { repo.items(0); fail(); } catch (IllegalArgumentException expected) { }
        try { repo.list(); fail(); } catch (SQLException expected) { assertEquals("access denied", expected.getMessage()); }
    }
    private ManagerPrefactorsRepository pages(long[] ids, List<String> events) {
        int[] index = {-1};
        ResultSet rows = proxy(ResultSet.class, (p, m, a) -> {
            switch (m.getName()) {
                case "next": return ++index[0] < ids.length;
                case "getLong": return "id".equals(a[0]) ? ids[index[0]] : 0L;
                case "wasNull": return false;
                case "getString": case "getBigDecimal": return null;
                case "close": return null;
                default: throw new AssertionError(m.getName());
            }
        });
        PreparedStatement statement = proxy(PreparedStatement.class, (p, m, a) -> {
            switch (m.getName()) {
                case "setQueryTimeout": assertEquals(15, a[0]); return null;
                case "executeQuery": return rows;
                case "setLong": events.add("cursor=" + a[1]); return null;
                case "close": return null;
                default: throw new AssertionError(m.getName());
            }
        });
        Connection connection = proxy(Connection.class, (p, m, a) -> {
            if (m.getName().equals("prepareStatement")) { events.add((String)a[0]); return statement; }
            if (m.getName().equals("close")) return null;
            throw new AssertionError(m.getName());
        });
        return new ManagerPrefactorsRepository(() -> connection);
    }
    @Test public void olderPageBindsExclusiveCursorAndPreservesOrder() throws Exception {
        List<String> events = new ArrayList<>();
        List<ManagerPrefactorsRepository.Prefactor> rows = pages(new long[]{19, 12, 1}, events).listBefore(20);
        assertEquals(3, rows.size()); assertEquals(19, rows.get(0).id); assertEquals(1, rows.get(2).id);
        assertEquals(ManagerPrefactorsRepository.BEFORE_SQL, events.get(0));
        assertEquals("cursor=20", events.get(1));
        assertThrows(UnsupportedOperationException.class, () -> rows.clear());
    }
    @Test public void invalidOrRepeatedCursorsAndOversizedPagesFailClosed() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> pages(new long[0], new ArrayList<>()).listBefore(0));
        for (long[] ids : new long[][]{{20}, {19,19}, {18,19}, {0}})
            assertThrows(SQLException.class, () -> pages(ids, new ArrayList<>()).listBefore(20));
        long[] ids = new long[201]; for (int i = 0; i < ids.length; i++) ids[i] = 201 - i;
        assertThrows(SQLException.class, () -> pages(ids, new ArrayList<>()).list());
    }
    @Test public void exactLookupDoesNotConfuseDenialOrMalformedResultWithNoMatch() throws Exception {
        List<String> events = new ArrayList<>();
        assertNull(pages(new long[]{}, events).findById(5));
        assertEquals(ManagerPrefactorsRepository.FIND_SQL, events.get(0));
        assertEquals("cursor=5", events.get(1));
        assertEquals(5, pages(new long[]{5}, new ArrayList<>()).findById(5).id);
        assertThrows(SQLException.class, () -> pages(new long[]{4}, new ArrayList<>()).findById(5));
        assertThrows(SQLException.class, () -> pages(new long[]{5,5}, new ArrayList<>()).findById(5));
        assertThrows(IllegalArgumentException.class, () -> pages(new long[]{}, new ArrayList<>()).findById(0));
        assertThrows(SQLException.class, () -> new ManagerPrefactorsRepository(() -> { throw new SQLException("denied"); }).findById(5));
    }
}
