package ir.meelano.salesmanager;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
public class ConnectionSetupInputsTest {
    @Test public void acceptsBlankAndLocalDigits() {
        assertEquals(1433, ConnectionSetupInputs.port(""));
        assertEquals(5050, ConnectionSetupInputs.port("۵۰۵۰"));
        assertEquals(1433, ConnectionSetupInputs.port("١٤٣٣"));
    }
    @Test public void rejectsMalformedAndOutOfRangePorts() {
        for (String s : new String[]{"0", "65536", "-1", "1.2", "999999999999", "abc"})
            assertEquals(-1, ConnectionSetupInputs.port(s));
    }
}
