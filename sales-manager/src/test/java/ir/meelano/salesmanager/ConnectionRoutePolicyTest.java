package ir.meelano.salesmanager;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class ConnectionRoutePolicyTest {
    @Test public void lastVerifiedRouteWinsRegardlessOfOtherSavedAddress() {
        assertEquals("lan", ConnectionRoutePolicy.select("lan", true, true));
        assertEquals("wan", ConnectionRoutePolicy.select("wan", true, true));
    }
    @Test public void neverFallsBackToUnselectedEndpoint() {
        assertEquals("", ConnectionRoutePolicy.select("lan", false, true));
        assertEquals("", ConnectionRoutePolicy.select("wan", true, false));
    }
    @Test public void legacyProfileMustHaveExactlyOneEndpoint() {
        assertEquals("lan", ConnectionRoutePolicy.select("", true, false));
        assertEquals("wan", ConnectionRoutePolicy.select("", false, true));
        assertEquals("", ConnectionRoutePolicy.select("", true, true));
        assertEquals("", ConnectionRoutePolicy.select("", false, false));
    }
}
