package ir.meelano.salesmanager;

import org.junit.Test;
import static org.junit.Assert.*;

public class DecisionUiPolicyTest {
    @Test public void releaseAndIncompleteOrMissingReviewsAreAlwaysBlocked() {
        assertFalse(DecisionUiPolicy.canStart(false, new boolean[]{true, true}));
        assertFalse(DecisionUiPolicy.canStart(false, new boolean[]{false}));
        assertFalse(DecisionUiPolicy.canStart(true, null));
        assertFalse(DecisionUiPolicy.canStart(true, new boolean[]{}));
        assertFalse(DecisionUiPolicy.canStart(true, new boolean[]{true, false, true}));
        assertTrue(DecisionUiPolicy.canStart(true, new boolean[]{true}));
        assertTrue(DecisionUiPolicy.canStart(true, new boolean[]{true, true, true}));
    }
}
