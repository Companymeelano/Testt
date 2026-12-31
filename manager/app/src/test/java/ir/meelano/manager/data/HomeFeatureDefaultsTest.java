package ir.meelano.manager.data;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Regression coverage for the dashboard widgets that this build actually exposes. */
public class HomeFeatureDefaultsTest {
    @Test public void defaultOrderContainsEachActiveWidgetExactlyOnce() {
        String[] order = Settings.HOME_ORDER_DEFAULT.split(",");
        Set<String> unique = new HashSet<>();
        for (String key : order) assertTrue("duplicate/empty dashboard key: " + key, unique.add(key));
        assertEquals(7, order.length);
        assertEquals("kpis", order[0]);
        assertEquals("alerts", order[1]);
        assertEquals("due", order[2]);
        assertEquals("returns", order[3]);
        assertEquals("sales_insight", order[4]);
        assertEquals("cash_mix", order[5]);
        assertEquals("eod", order[6]);
    }

}
