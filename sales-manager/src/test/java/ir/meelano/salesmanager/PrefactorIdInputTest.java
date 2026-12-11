package ir.meelano.salesmanager;

import org.junit.Test;
import static org.junit.Assert.*;

public class PrefactorIdInputTest {
    @Test public void handlesLocalAndAsciiDigits() {
        assertEquals(123, PrefactorIdInput.parse(" ۱۲٣ "));
        assertEquals(Long.MAX_VALUE, PrefactorIdInput.parse("9223372036854775807"));
    }
    @Test public void rejectsInvalidAndOverflowValues() {
        for (String bad : new String[]{null, "", "0", "-1", "+1", "1 2", "1.0", "1;drop", "9223372036854775808", "12345678901234567890"})
            assertThrows(IllegalArgumentException.class, () -> PrefactorIdInput.parse(bad));
    }
}
