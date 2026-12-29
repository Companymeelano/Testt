package ir.meelano.android;

import org.junit.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class VisitorPreloadProgressTest {
    @Test public void oneSlowProductsQueryExplainsTheNinetyFivePercentPlateau() {
        Map<String, String> states = new HashMap<>();
        states.put("products", "run");
        states.put("customers", "ok");
        states.put("dashboard", "ok");
        states.put("reports", "ok");
        Map<String, Long> startedAt = new HashMap<>();
        startedAt.put("products", 1000L);

        assertEquals(95.2f, VisitorPreloadProgress.calculate(states, startedAt, 10000L), 0.01f);
    }

    @Test public void timingOutQueuedOrRunningStepsReleasesProgressToOneHundred() {
        Map<String, String> states = new HashMap<>();
        states.put("products", "run");
        states.put("customers", "ok");
        states.put("dashboard", "ok");
        // The reports task can still be queued behind the three-worker preload pool.

        List<VisitorPreloadProgress.Step> pending = VisitorPreloadProgress.markPendingAsTimedOut(states);

        assertEquals(2, pending.size());
        assertEquals("timeout", states.get("products"));
        assertEquals("timeout", states.get("reports"));
        assertTrue(VisitorPreloadProgress.isTerminal(states.get("products")));
        assertEquals(100f, VisitorPreloadProgress.calculate(states, new HashMap<>(), 10000L), 0f);
    }
}
