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

public class ManagerProductsRepositoryTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> t, java.lang.reflect.InvocationHandler h) {
        return (T) Proxy.newProxyInstance(t.getClassLoader(), new Class<?>[]{t}, h);
    }
    private ManagerProductsRepository mock(long amountCount, BigDecimal sum, List<String> events) {
        boolean[] first = {true};
        ResultSet rows = proxy(ResultSet.class, (p, m, a) -> {
            switch (m.getName()) {
                case "next": boolean value = first[0]; first[0] = false; return value;
                case "getString": return (String) a[0];
                case "getLong": return "amount_count".equals(a[0]) ? amountCount : 2L;
                case "wasNull": return false;
                case "getBigDecimal": return "quantity_sum".equals(a[0]) ? new BigDecimal("1.2500") : sum;
                case "close": events.add("rows"); return null;
                default: throw new AssertionError(m.getName());
            }
        });
        CallableStatement st = proxy(CallableStatement.class, (p, m, a) -> {
            if (m.getName().equals("executeQuery")) return rows;
            if (m.getName().equals("close")) { events.add("statement"); return null; }
            throw new AssertionError(m.getName());
        });
        Connection c = proxy(Connection.class, (p, m, a) -> {
            if (m.getName().equals("prepareCall")) { events.add((String)a[0]); return st; }
            if (m.getName().equals("close")) { events.add("connection"); return null; }
            throw new AssertionError(m.getName());
        });
        return new ManagerProductsRepository(() -> c);
    }
    @Test public void aggregatesRemainExactAndResourcesClose() throws Exception {
        List<String> events = new ArrayList<>();
        List<ManagerProductsRepository.Product> products = mock(1, new BigDecimal("123456789012.34"), events).list();
        assertEquals(1, products.size()); assertEquals(2, products.get(0).lines); assertEquals(1, products.get(0).amounts);
        assertEquals(new BigDecimal("123456789012.34"), products.get(0).amountSum);
        assertEquals(new BigDecimal("1.2500"), products.get(0).quantitySum);
        assertEquals("{call meelano_sales_manager.prefactor_products}", events.get(0));
        assertEquals("rows", events.get(1)); assertEquals("statement", events.get(2)); assertEquals("connection", events.get(3));
        try { products.clear(); fail(); } catch (UnsupportedOperationException expected) { }
    }
    @Test public void nullAmountsAreNotTurnedIntoZero() throws Exception {
        assertNull(mock(0, null, new ArrayList<>()).list().get(0).amountSum);
    }
    @Test public void inconsistentAggregatesAreRejected() throws Exception {
        try { mock(1, null, new ArrayList<>()).list(); fail(); } catch (SQLException expected) { }
        try { mock(3, BigDecimal.ONE, new ArrayList<>()).list(); fail(); } catch (SQLException expected) { }
    }
    @Test public void denialIsNotAnEmptyReport() throws Exception {
        ManagerProductsRepository repo = new ManagerProductsRepository(() -> { throw new SQLException("denied"); });
        try { repo.list(); fail(); } catch (SQLException expected) { assertEquals("denied", expected.getMessage()); }
    }
}
