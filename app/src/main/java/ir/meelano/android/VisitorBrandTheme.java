package ir.meelano.android;

/** Map legacy visitor palettes to the corresponding branded light/dark mode without erasing preferences. */
final class VisitorBrandTheme {
    static final String LIGHT = "emerald_royal";
    static final String DARK = "meelano_emerald_dark";
    static final String AUTO = "auto_system";
    private VisitorBrandTheme() { }
    static String resolve(String saved, boolean systemDark) {
        if (AUTO.equals(saved)) return systemDark ? DARK : LIGHT;
        if (DARK.equals(saved) || "onyx_gold".equals(saved) || "noir_aurora".equals(saved)
                || "royal_amethyst".equals(saved) || "espresso_gold".equals(saved)) return DARK;
        return LIGHT;
    }
}
