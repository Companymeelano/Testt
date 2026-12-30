package ir.meelano.manager.screens;

import ir.meelano.manager.core.ReportCatalog;
import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class ReportSectionPaletteTest {
    @Test
    public void everyReportFamilyHasItsOwnAccentInBothSkins() {
        Set<String> sections = new HashSet<>();
        for (ReportCatalog.Spec spec : ReportCatalog.ALL) sections.add(spec.section);
        sections.add(ReportCatalog.TREASURY);

        assertTrue("catalog should exercise the complete section palette", sections.size() >= 17);
        assertDistinct(sections, true);
        assertDistinct(sections, false);
    }

    private static void assertDistinct(Set<String> sections, boolean light) {
        Set<Integer> colors = new HashSet<>();
        for (String section : sections) {
            int color = ReportsScreen.accentForSection(section, light);
            assertTrue(section + " should not use the neutral fallback", color != 0xFF667085 && color != 0xFF9AA3B5);
            assertTrue("duplicate " + (light ? "light" : "dark") + " accent: " + section, colors.add(color));
        }
        assertEquals("each section needs a visually distinct accent", sections.size(), colors.size());
    }
}
