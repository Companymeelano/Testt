package ir.meelano.salesmanager;

import java.sql.SQLException;
import org.junit.Test;
import static org.junit.Assert.*;

public class AccessFailureDiagnosticTest {
    @Test public void classifiesKnownSqlCodesWithoutRevealingMessages() {
        int[] codes = {18456, 4060, 2812, 229, 51002, 207, 208};
        AccessFailureDiagnostic.Kind[] expected = {AccessFailureDiagnostic.Kind.LOGIN, AccessFailureDiagnostic.Kind.DATABASE,
                AccessFailureDiagnostic.Kind.PROCEDURE_MISSING, AccessFailureDiagnostic.Kind.PERMISSION,
                AccessFailureDiagnostic.Kind.ROLE_DENIED, AccessFailureDiagnostic.Kind.SCHEMA, AccessFailureDiagnostic.Kind.SCHEMA};
        for (int i = 0; i < codes.length; i++) {
            AccessFailureDiagnostic.Kind kind = AccessFailureDiagnostic.classify(true, true, new SQLException("secret password", "S0001", codes[i]));
            assertEquals(expected[i], kind); assertFalse(AccessFailureDiagnostic.message(kind).contains("secret"));
        }
        assertEquals(AccessFailureDiagnostic.Kind.PROFILE, AccessFailureDiagnostic.classify(false, false, new Exception()));
        assertEquals(AccessFailureDiagnostic.Kind.CONNECTION, AccessFailureDiagnostic.classify(true, false, new SQLException("network", "08S01", 0)));
        assertEquals(AccessFailureDiagnostic.Kind.UNKNOWN, AccessFailureDiagnostic.classify(true, true, new SQLException("other", "S0001", 0)));
        assertEquals(AccessFailureDiagnostic.Kind.CONNECTION, AccessFailureDiagnostic.classify(true, false, new SQLException("misleading", "S0001", 2812)));
    }
    @Test public void readsNestedAndChainedSqlExceptions() {
        SQLException outer = new SQLException("outer"); outer.setNextException(new SQLException("denied", "S0001", 51002));
        assertEquals(AccessFailureDiagnostic.Kind.ROLE_DENIED, AccessFailureDiagnostic.classify(true, true, new RuntimeException(outer)));
    }
}
