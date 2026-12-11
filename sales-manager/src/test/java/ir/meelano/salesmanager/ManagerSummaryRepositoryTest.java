package ir.meelano.salesmanager;

import org.junit.Test;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class ManagerSummaryRepositoryTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler h) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, h);
    }
    private ManagerSummaryRepository mock(long count, long known, BigDecimal sum, List<String> events) {
        int[] index = {0};
        ResultSet result = proxy(ResultSet.class, (p, m, a) -> {
            switch (m.getName()) {
                case "next": return index[0]++ == 0;
                case "getLong": return "total_count".equals(a[0]) ? count : known;
                case "wasNull": return false;
                case "getBigDecimal": return sum;
                case "close": events.add("result closed"); return null;
                default: throw new AssertionError(m.getName());
            }
        });
        CallableStatement st = proxy(CallableStatement.class, (p, m, a) -> {
            if (m.getName().equals("executeQuery")) return result;
            if (m.getName().equals("close")) { events.add("statement closed"); return null; }
            throw new AssertionError(m.getName());
        });
        Connection c = proxy(Connection.class, (p, m, a) -> {
            if (m.getName().equals("prepareCall")) { events.add((String) a[0]); return st; }
            if (m.getName().equals("close")) { events.add("connection closed"); return null; }
            throw new AssertionError(m.getName());
        });
        return new ManagerSummaryRepository(() -> c);
    }
    @Test public void readsExactAmountAndClosesResources() throws Exception {
        List<String> events = new ArrayList<>();
        ManagerSummaryRepository.Summary summary = mock(3, 2, new BigDecimal("123456789012345.67"), events).read();
        assertEquals(3, summary.totalCount); assertEquals(2, summary.amountCount);
        assertEquals(new BigDecimal("123456789012345.67"), summary.sum);
        assertEquals("{call meelano_sales_manager.prefactor_summary}", events.get(0));
        assertEquals("result closed", events.get(1)); assertEquals("statement closed", events.get(2)); assertEquals("connection closed", events.get(3));
    }
    @Test public void unknownAmountIsNotTreatedAsZero() throws Exception {
        ManagerSummaryRepository.Summary summary = mock(5, 0, null, new ArrayList<>()).read();
        assertNull(summary.sum); assertEquals(5, summary.totalCount);
    }
    @Test public void malformedCountsFailClosed() throws Exception {
        try { mock(2, 3, BigDecimal.ONE, new ArrayList<>()).read(); fail(); } catch (SQLException expected) { }
        try { mock(2, 1, null, new ArrayList<>()).read(); fail(); } catch (SQLException expected) { }
    }
    @Test public void denialDoesNotLookLikeAnEmptyReport() throws Exception {
        ManagerSummaryRepository repo = new ManagerSummaryRepository(() -> { throw new SQLException("denied"); });
        try { repo.read(); fail(); } catch (SQLException expected) { assertEquals("denied", expected.getMessage()); }
    }
}
