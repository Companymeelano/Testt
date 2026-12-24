package ir.meelano.android;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MeelanoDesignKitTest {
    @Test public void fieldSalesRolesUseTheVisitorVisualLanguage() {
        assertTrue(MeelanoDesignKit.isFieldSalesRole("visitor"));
        assertTrue(MeelanoDesignKit.isFieldSalesRole("کارمند بخش فروش"));
        assertTrue(MeelanoDesignKit.isFieldSalesRole("distributor"));
        assertTrue(MeelanoDesignKit.isFieldSalesRole("senior"));
    }

    @Test public void managementAndUnrecognizedRolesDoNotUseTheVisitorOnlyHero() {
        assertFalse(MeelanoDesignKit.isFieldSalesRole("admin"));
        assertFalse(MeelanoDesignKit.isFieldSalesRole("مدیر"));
        assertFalse(MeelanoDesignKit.isFieldSalesRole("warehouse"));
        assertFalse(MeelanoDesignKit.isFieldSalesRole("accountant"));
        assertFalse(MeelanoDesignKit.isFieldSalesRole("unknown role"));
        assertFalse(MeelanoDesignKit.isFieldSalesRole(null));
    }

    @Test public void visitorHeroSelectionPreservesDedicatedAppsAndScopesUnifiedAppByRole() {
        assertTrue(MeelanoDesignKit.useVisitorHero(true, false, "admin"));
        assertFalse(MeelanoDesignKit.useVisitorHero(false, true, "visitor"));
        assertTrue(MeelanoDesignKit.useVisitorHero(true, true, "visitor"));
        assertFalse(MeelanoDesignKit.useVisitorHero(true, true, "manager"));
    }

    @Test public void visitorWorkflowRibbonIsLimitedToLandingAndVisitScreensInUnifiedApp() {
        assertTrue(MeelanoDesignKit.showVisitorFlow(true, "visitor_dashboard"));
        assertTrue(MeelanoDesignKit.showVisitorFlow(true, "visit"));
        assertFalse(MeelanoDesignKit.showVisitorFlow(true, "dashboard"));
        assertFalse(MeelanoDesignKit.showVisitorFlow(true, "warehouse"));
        assertFalse(MeelanoDesignKit.showVisitorFlow(true, "settings"));
    }

    @Test public void dedicatedEditionsKeepTheirExistingWorkflowRibbon() {
        assertTrue(MeelanoDesignKit.showVisitorFlow(false, "settings"));
    }

    @Test public void visitSectionHasItsOwnStudioHeroGlyphAndLabel() {
        assertEquals("✦", MeelanoDesignKit.glyph("visit"));
        assertEquals("ویزیت", MeelanoDesignKit.label("visit"));
    }

    @Test public void publicBrandingIsScopedToUnifiedFlavor() {
        String source = "پخش درخشان • Pakhsh Darakhshan • Darakhshan";
        assertTrue("میلانو • Milano • Milano".equals(MeelanoDesignKit.publicBrandText(source, true)));
        assertTrue(source.equals(MeelanoDesignKit.publicBrandText(source, false)));
        assertTrue(MeelanoDesignKit.publicBrandText(null, true) == null);
        assertTrue("گروه فنی مهندسی میلانو".equals(MeelanoDesignKit.developerCredit("Milad Yaghoobi", true)));
        assertTrue("Milad Yaghoobi".equals(MeelanoDesignKit.developerCredit("Milad Yaghoobi", false)));
    }
}
