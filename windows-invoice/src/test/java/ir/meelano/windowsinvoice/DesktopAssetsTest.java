package ir.meelano.windowsinvoice;

import java.io.InputStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Shipping the font with the runtime keeps Persian rendering independent of system installation. */
class DesktopAssetsTest {
    @Test void bothVazirmatnFacesAndTheirLicenseArePackaged() throws Exception {
        for (String resource : new String[]{"/fonts/Vazirmatn-Regular.ttf", "/fonts/Vazirmatn-Bold.ttf", "/fonts/Vazirmatn-OFL-LICENSE.txt", "/icons/meelano-invoice.png"}) {
            try (InputStream stream = getClass().getResourceAsStream(resource)) {
                assertNotNull(stream, resource);
                assertTrue(stream.read() >= 0, resource + " must not be empty");
            }
        }
    }
}
