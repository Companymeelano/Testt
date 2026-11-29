package ir.meelano.windowsinvoice;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LatestSearchTest {
    @Test void rejectsPreviousRequestsAndChangedInput() {
        assertTrue(LatestSearch.isCurrent(7, 7, "کالا", "  کالا  "));
        assertFalse(LatestSearch.isCurrent(6, 7, "کالا", "کالا"));
        assertFalse(LatestSearch.isCurrent(7, 7, "کالا", "کالای دیگر"));
        assertFalse(LatestSearch.isCurrent(7, 7, "کالا", null));
    }
}
