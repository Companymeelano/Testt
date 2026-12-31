package ir.meelano.manager.data;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class SettingsThemeTest {
    @Test public void themeNormalizationKeepsEverySupportedSkinAndFailsSafely() {
        assertEquals("dark", Settings.normalizeThemeMode("dark"));
        assertEquals("light", Settings.normalizeThemeMode("light"));
        assertEquals("meelano", Settings.normalizeThemeMode("meelano"));
        assertEquals("meelano", Settings.normalizeThemeMode("nuts"));
        assertEquals("meelano", Settings.normalizeThemeMode(null));
        assertEquals("meelano", Settings.normalizeThemeMode("unknown"));
    }
}
