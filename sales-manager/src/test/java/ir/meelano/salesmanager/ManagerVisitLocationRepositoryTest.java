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

public class ManagerVisitLocationRepositoryTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }
    private ManagerVisitLocationRepository mock(int count, long id, Double lat, Double lng, List<String> events) {
        int[] i = {0}; boolean[] lastNull = {false};
        ResultSet rows = proxy(ResultSet.class, (p, m, a) -> {
            switch (m.getName()) {
                case "next": return i[0]++ < count;
                case "getLong": assertEquals("id", a[0]); lastNull[0] = false; return id;
                case "getDouble": Double v = "lat".equals(a[0]) ? lat : lng; lastNull[0] = v == null; return v == null ? 0.0 : v;
                case "wasNull": return lastNull[0];
                case "close": events.add("rows closed"); return null;
                default: throw new AssertionError(m.getName());
            }
        });
        CallableStatement statement = proxy(CallableStatement.class, (p, m, a) -> {
            switch (m.getName()) {
                case "setLong": events.add("id=" + a[1]); return null;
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
        return new ManagerVisitLocationRepository(() -> connection);
    }
    @Test public void returnsOnlyValidatedCoordinatesAndClosesResources() throws Exception {
        List<String> events = new ArrayList<>();
        ManagerVisitLocationRepository.Coordinates c = mock(1, 61, 35.7, 51.4, events).get(61);
        assertEquals(35.7, c.latitude, 0.00001); assertEquals(51.4, c.longitude, 0.00001);
        assertEquals("{call meelano_sales_manager.visit_coordinates(?)}", events.get(0));
        assertEquals("id=61", events.get(1)); assertTrue(events.contains("rows closed"));
        assertTrue(events.contains("statement closed")); assertTrue(events.contains("connection closed"));
    }
    @Test public void missingOrInvalidCoordinatesNeverBecomeZeroOrAValidMap() throws Exception {
        assertNull(mock(0, 61, 0.0, 0.0, new ArrayList<>()).get(61));
        assertNull(mock(1, 61, null, 51.4, new ArrayList<>()).get(61));
        for (double[] invalid : new double[][]{{91, 0}, {-91, 0}, {0, 181}, {0, -181}, {Double.NaN, 1}, {1, Double.POSITIVE_INFINITY}})
            assertThrows(SQLException.class, () -> mock(1, 61, invalid[0], invalid[1], new ArrayList<>()).get(61));
        assertThrows(SQLException.class, () -> mock(2, 61, 1.0, 1.0, new ArrayList<>()).get(61));
        assertThrows(SQLException.class, () -> mock(1, 62, 1.0, 1.0, new ArrayList<>()).get(61));
        assertThrows(IllegalArgumentException.class, () -> mock(1, 61, 1.0, 1.0, new ArrayList<>()).get(0));
        assertThrows(SQLException.class, () -> new ManagerVisitLocationRepository(() -> { throw new SQLException("denied"); }).get(61));
    }
}
