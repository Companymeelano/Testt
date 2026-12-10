package ir.meelano.android;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import static org.junit.Assert.assertEquals;

public class VisitorRecentMessagesTest {
    @Test public void countsSetDifferenceIncludingOlderScheduledIds() {
        assertEquals(2, VisitorRecentMessages.countNew(new HashSet<>(Arrays.asList("10", "12")), new HashSet<>(Arrays.asList("9", "12", "13"))));
    }
    @Test public void emptyVisibleSetHasNoNewMessages() {
        assertEquals(0, VisitorRecentMessages.countNew(Collections.singleton("7"), Collections.emptySet()));
    }
}
