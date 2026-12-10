package ir.meelano.android;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
public class VisitorBrandThemeTest {
    @Test public void preservesLightOrDarkIntentForLegacyPalettes() {
        assertEquals(VisitorBrandTheme.LIGHT, VisitorBrandTheme.resolve("azure_diamond", false));
        assertEquals(VisitorBrandTheme.DARK, VisitorBrandTheme.resolve("noir_aurora", false));
        assertEquals(VisitorBrandTheme.DARK, VisitorBrandTheme.resolve("onyx_gold", false));
    }
    @Test public void autoFollowsSystemAndExplicitModesStayStable() {
        assertEquals(VisitorBrandTheme.DARK, VisitorBrandTheme.resolve(VisitorBrandTheme.AUTO, true));
        assertEquals(VisitorBrandTheme.LIGHT, VisitorBrandTheme.resolve(VisitorBrandTheme.AUTO, false));
        assertEquals(VisitorBrandTheme.LIGHT, VisitorBrandTheme.resolve(VisitorBrandTheme.LIGHT, true));
        assertEquals(VisitorBrandTheme.DARK, VisitorBrandTheme.resolve(VisitorBrandTheme.DARK, false));
    }
}
