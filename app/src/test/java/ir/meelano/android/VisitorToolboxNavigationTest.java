package ir.meelano.android;

import org.junit.Test;
import static org.junit.Assert.*;

public class VisitorToolboxNavigationTest {
    @Test public void onlyStandaloneVisitorToolboxReturnsToToolbox() {
        assertTrue(VisitorToolboxNavigation.returnToToolbox(true, "visitor_more"));
        assertFalse(VisitorToolboxNavigation.returnToToolbox(false, "visitor_more"));
        assertFalse(VisitorToolboxNavigation.returnToToolbox(true, "cart"));
        assertFalse(VisitorToolboxNavigation.returnToToolbox(true, "visit"));
        assertFalse(VisitorToolboxNavigation.returnToToolbox(true, null));
    }
}
