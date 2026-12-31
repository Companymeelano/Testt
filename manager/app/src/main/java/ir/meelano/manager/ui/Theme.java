package ir.meelano.manager.ui;

import ir.meelano.manager.R;
import ir.meelano.manager.core.Diag;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

import ir.meelano.manager.core.Jalali;
import ir.meelano.manager.data.Settings;

/**
 * MEELANO theme engine: obsidian, ivory and executive-emerald skins applied to the WHOLE app at runtime.
 *
 * Colors are plain static fields (not constants) on purpose: every screen,
 * chart and drawable reads them fresh on each render, so switching theme +
 * re-render is all it takes. GOLD / GOLD_SOFT always mean «the current
 * accent», whatever the user picked.
 */
public final class Theme {
    private Theme() { }

    /** Round optional layout gaps to the shared four-dp rhythm. */
    public static int snapSpacingDp(int requestedDp) {
        if (requestedDp <= 0) return 0;
        return Math.max(4, Math.round(requestedDp / 4f) * 4);
    }

    // ---------------- dynamic palette (set by apply) ----------------
    public static int BG = 0xFF0C1220;
    public static int SURFACE = 0xFF151D31;
    public static int SURFACE2 = 0xFF1D2742;
    /** Current primary accent (gold in obsidian, emerald in the signature MEELANO skin). */
    public static int GOLD = 0xFFD9AE5A;
    /** Current accent's readable soft companion. */
    public static int GOLD_SOFT = 0xFFF1D493;
    public static int TEXT = 0xFFF4EFE4;
    public static int MUTED = 0xFF9AA3B5;
    public static int SUCCESS = 0xFF35C26E;
    public static int DANGER = 0xFFE5484D;
    public static int WARNING = 0xFFF5A524;
    public static int INFO = 0xFF4FA3FF;
    public static int VIOLET = 0xFF9A7BFF;
    public static int STEEL = 0xFF7C8DA6;
    /** Fixed hues for sales and purchases: they must stand out from the gold/theme accent. */
    public static final int SALES_HUE = 0xFFFF8A3D;
    public static final int BUY_HUE = 0xFFFF5FA2;

    private static boolean light = false;
    /** Signature MEELANO executive-emerald skin, distinct from ivory and obsidian. */
    private static boolean meelano = false;
    public static boolean isMeelano() { return meelano; }

    /** Official MEELANO crown-M mark, in the matching emerald colorway when selected. */
    public static int logoRes() {
        return meelano ? R.drawable.meelano_emerald : R.drawable.meelano_3d;
    }
    /** Application context, used to resolve branded bitmap artwork. */
    private static Context appCtx;
    /** Mirror of !light for call sites (charts, tables). */
    public static boolean DARK = true;
    private static float fontScale = 1f;
    private static float density = 3f;
    /** Screen width is not a reliable proxy for viewing distance; avoid a second width-based type multiplier. */
    private static float typeScale = 1f;
    /** Shared minimum control height for comfortable, forgiving touch targets. */
    public static final int TOUCH_TARGET_DP = 48;
    private static Typeface regular;
    private static Typeface bold;

    /** Deep ink and warm ivory chosen to keep accent controls legible in both skins. */
    private static final int ACCENT_INK = 0xFF111827;
    private static final int ACCENT_PAPER = 0xFFFFFCF5;

    public static boolean isLight() { return light; }

    /**
     * Header and navigation use the MEELANO emerald artwork set. Content icons retain their
     * own subject artwork and fall back safely when a dedicated emerald twin is unavailable.
     */
    public static int chrome3d(int vector) {
        int base = icon3d(vector);
        if (!meelano || appCtx == null || !isIcon3d(base)) return base;
        try {
            String n = appCtx.getResources().getResourceEntryName(base);
            // The medallions of the gold set have their own name; the emerald twin is the same
            // subject in the emerald set (icon3d_medal_sales -> icon3d_emerald_sales).
            String twin = ir.meelano.manager.core.IconArt.emeraldName(n);
            if (twin.isEmpty()) return base;
            int e = appCtx.getResources().getIdentifier(twin, "drawable", appCtx.getPackageName());
            return e != 0 ? e : base;
        } catch (Exception ignored) { return base; }
    }

    /**
     * The 3D icon of the MEELANO dashboard: the emerald twin of the section's icon,
     * so the board, header and tab bar read as one family. The medallion names are folded
     * to their plain twin (medal_sales -> sales); missing twins keep the source artwork.
     */
    public static int emerald3d(int vector) {
        int base = icon3d(vector);
        if (!meelano || appCtx == null || !isIcon3d(base)) return base;
        try {
            String n = appCtx.getResources().getResourceEntryName(base);
            if (!n.startsWith("icon3d_")) return base;
            String key = n.substring(7);
            if (key.startsWith("medal_")) key = key.substring(6);
            int e = appCtx.getResources().getIdentifier("icon3d_emerald_" + key, "drawable", appCtx.getPackageName());
            return e != 0 ? e : base;
        } catch (Exception ignored) { return base; }
    }

    public static int icon3d(int vector) {
        // A coherent 3D set for the command room and financial sections, shared by all three themes.
        // The source artwork is a transparent emerald/gold medallion, so it remains legible on ivory and obsidian.
        if (vector == R.drawable.mi_warehouse) return R.drawable.icon3d_production;
        if (vector == R.drawable.mi_task_alt) return R.drawable.icon3d_closeout;
        if (vector == R.drawable.mi_military_tech) return R.drawable.icon3d_score;
        if (vector == R.drawable.mi_profit) return R.drawable.icon3d_profit;
        if (vector == R.drawable.mi_account_balance || vector == R.drawable.mi_account_balance_wallet) return R.drawable.icon3d_treasury;
        if (vector == R.drawable.mi_directions_car || vector == R.drawable.mi_local_shipping) return R.drawable.icon3d_logistics;
        if (vector == R.drawable.mi_mic) return R.drawable.icon3d_voice;
        if (vector == R.drawable.mi_admin_panel_settings) return R.drawable.icon3d_dark_roles;
        if (vector == R.drawable.mi_request_quote) return R.drawable.icon3d_medal_sales;
        if (vector == R.drawable.mi_add_shopping_cart) return R.drawable.icon3d_medal_purchase;
        if (vector == R.drawable.mi_warning) return R.drawable.icon3d_medal_alert;
        if (!light && !meelano) {
            // Obsidian skin: icons rendered on near-black, with a brighter gold glow.
            if (vector == R.drawable.mi_lightbulb) return R.drawable.icon3d_dark_assistant;
            if (vector == R.drawable.mi_trending_down) return R.drawable.icon3d_dark_cash_out;
            if (vector == R.drawable.mi_assignment_return) return R.drawable.icon3d_dark_refresh;
            if (vector == R.drawable.mi_trending_up) return R.drawable.icon3d_dark_dollar;
            if (vector == R.drawable.mi_diamond) return R.drawable.icon3d_dark_gold;
            if (vector == R.drawable.mi_search) return R.drawable.icon3d_dark_search;
            if (vector == R.drawable.mi_refresh) return R.drawable.icon3d_dark_refresh;
            if (vector == R.drawable.mi_contrast) return R.drawable.icon3d_dark_theme;
            if (vector == R.drawable.mi_zoom) return R.drawable.icon3d_dark_zoom;
            if (vector == R.drawable.mi_point_of_sale) return R.drawable.icon3d_dark_sales;
            if (vector == R.drawable.mi_shopping_cart) return R.drawable.icon3d_dark_purchase;
            if (vector == R.drawable.mi_group) return R.drawable.icon3d_dark_customers;
            if (vector == R.drawable.mi_home) return R.drawable.icon3d_dark_home;
            if (vector == R.drawable.mi_settings) return R.drawable.icon3d_dark_settings;
            if (vector == R.drawable.mi_star_shine) return R.drawable.icon3d_dark_assistant;
            if (vector == R.drawable.mi_receipt_long) return R.drawable.icon3d_dark_cash_in;
            if (vector == R.drawable.mi_payments) return R.drawable.icon3d_dark_cash_out;
            if (vector == R.drawable.mi_cheque) return R.drawable.icon3d_dark_cheque;
            if (vector == R.drawable.mi_inventory_2) return R.drawable.icon3d_dark_inventory;
            if (vector == R.drawable.mi_bar_chart) return R.drawable.icon3d_dark_reports;
            if (vector == R.drawable.mi_person) return R.drawable.icon3d_dark_account;
            if (vector == R.drawable.mi_grid_view) return R.drawable.icon3d_dark_products;
            if (vector == R.drawable.mi_widgets) return R.drawable.icon3d_dark_more;
            if (vector == R.drawable.mi_calendar_month) return R.drawable.icon3d_dark_dues;
        }
        if (vector == R.drawable.mi_grid_view) return R.drawable.icon3d_products;
        if (vector == R.drawable.mi_star_shine) return R.drawable.icon3d_assistant;
        if (vector == R.drawable.mi_widgets) return R.drawable.icon3d_more;
        if (vector == R.drawable.mi_calendar_month) return R.drawable.icon3d_dues;
        if (vector == R.drawable.mi_zoom) return R.drawable.icon3d_zoom;
        if (vector == R.drawable.mi_sell) return light || meelano ? R.drawable.icon3d_light_tag : R.drawable.icon3d_dark_tag;
        if (vector == R.drawable.mi_point_of_sale) return meelano ? R.drawable.icon3d_medal_sales : R.drawable.icon3d_sales;
        if (vector == R.drawable.mi_shopping_cart) return meelano ? R.drawable.icon3d_medal_purchase : R.drawable.icon3d_purchase;
        if (vector == R.drawable.mi_receipt_long) return meelano ? R.drawable.icon3d_medal_cash_in : R.drawable.icon3d_cash_in;
        if (vector == R.drawable.mi_payments) return meelano ? R.drawable.icon3d_medal_cash_out : R.drawable.icon3d_cash_out;
        if (vector == R.drawable.mi_cheque) return R.drawable.icon3d_cheque;
        if (vector == R.drawable.mi_inventory_2) return R.drawable.icon3d_inventory;
        if (vector == R.drawable.mi_group) return R.drawable.icon3d_customers;
        if (vector == R.drawable.mi_bar_chart) return R.drawable.icon3d_reports;
        if (vector == R.drawable.mi_settings) return R.drawable.icon3d_settings;
        if (vector == R.drawable.mi_trending_up) return R.drawable.icon3d_dollar;
        if (vector == R.drawable.mi_diamond) return R.drawable.icon3d_gold;
        if (vector == R.drawable.mi_home) return R.drawable.icon3d_home;
        if (vector == R.drawable.mi_grid_view) return R.drawable.icon3d_inventory;
        if (vector == R.drawable.mi_person) return R.drawable.icon3d_account;
        if (vector == R.drawable.mi_search) return R.drawable.icon3d_search;
        if (vector == R.drawable.mi_refresh) return R.drawable.icon3d_refresh;
        if (vector == R.drawable.mi_contrast) return R.drawable.icon3d_theme;
        return vector;
    }

    /** True for bitmap 3D icons, which must not be tinted. */
    public static boolean isIcon3d(int res) {
        if (res == R.drawable.visitor3d_assistant || res == R.drawable.visitor3d_customers
                || res == R.drawable.visitor3d_prefactor || res == R.drawable.visitor3d_products
                || res == R.drawable.visitor3d_receipt) return true;
        // The emerald set is the signature MEELANO skin's 3D artwork. It is produced by
        // chrome3d(), so it must be recognized as bitmap art and never tinted like a glyph.
        if (res == R.drawable.icon3d_emerald_account || res == R.drawable.icon3d_emerald_assistant
                || res == R.drawable.icon3d_emerald_cash_in || res == R.drawable.icon3d_emerald_cash_out
                || res == R.drawable.icon3d_emerald_cheque || res == R.drawable.icon3d_emerald_coin
                || res == R.drawable.icon3d_emerald_customers || res == R.drawable.icon3d_emerald_dollar
                || res == R.drawable.icon3d_emerald_dues || res == R.drawable.icon3d_emerald_gold
                || res == R.drawable.icon3d_emerald_home || res == R.drawable.icon3d_emerald_inventory
                || res == R.drawable.icon3d_emerald_light_tag || res == R.drawable.icon3d_emerald_more
                || res == R.drawable.icon3d_emerald_products || res == R.drawable.icon3d_emerald_purchase
                || res == R.drawable.icon3d_emerald_refresh || res == R.drawable.icon3d_emerald_reports
                || res == R.drawable.icon3d_emerald_sales || res == R.drawable.icon3d_emerald_search
                || res == R.drawable.icon3d_emerald_settings || res == R.drawable.icon3d_emerald_theme
                || res == R.drawable.icon3d_emerald_zoom) return true;
        if (res == R.drawable.icon3d_dark_bell || res == R.drawable.icon3d_medal_alert) return true;
        if (res == R.drawable.icon3d_medal_account || res == R.drawable.icon3d_medal_refresh || res == R.drawable.icon3d_medal_theme || res == R.drawable.icon3d_medal_zoom || res == R.drawable.icon3d_medal_assistant || res == R.drawable.icon3d_medal_more || res == R.drawable.icon3d_medal_goldbar || res == R.drawable.icon3d_medal_dollar || res == R.drawable.icon3d_medal_coin) return true;
        if (res == R.drawable.icon3d_medal_home || res == R.drawable.icon3d_medal_customers
                || res == R.drawable.icon3d_medal_inventory || res == R.drawable.icon3d_medal_products
                || res == R.drawable.icon3d_medal_reports || res == R.drawable.icon3d_medal_settings
                || res == R.drawable.icon3d_medal_search || res == R.drawable.icon3d_medal_cheque
                || res == R.drawable.icon3d_medal_dues) return true;
        return res == R.drawable.icon3d_production
                || res == R.drawable.icon3d_closeout
                || res == R.drawable.icon3d_treasury || res == R.drawable.icon3d_logistics
                || res == R.drawable.icon3d_voice || res == R.drawable.icon3d_dark_roles
                || res == R.drawable.icon3d_score || res == R.drawable.icon3d_profit
                || res == R.drawable.icon3d_medal_sales || res == R.drawable.icon3d_medal_purchase
                || res == R.drawable.icon3d_medal_cash_in || res == R.drawable.icon3d_medal_cash_out
                || res == R.drawable.icon3d_sales || res == R.drawable.icon3d_purchase
                || res == R.drawable.icon3d_cash_in || res == R.drawable.icon3d_cash_out
                || res == R.drawable.icon3d_cheque || res == R.drawable.icon3d_inventory
                || res == R.drawable.icon3d_customers || res == R.drawable.icon3d_reports
                || res == R.drawable.icon3d_settings || res == R.drawable.icon3d_dollar
                || res == R.drawable.icon3d_gold || res == R.drawable.icon3d_coin
                || res == R.drawable.icon3d_home || res == R.drawable.icon3d_search
                || res == R.drawable.icon3d_account || res == R.drawable.icon3d_refresh
                || res == R.drawable.icon3d_theme || res == R.drawable.icon3d_products
                || res == R.drawable.icon3d_assistant || res == R.drawable.icon3d_more
                || res == R.drawable.icon3d_dues || res == R.drawable.icon3d_zoom
                || res == R.drawable.icon3d_dark_dollar || res == R.drawable.icon3d_dark_gold
                || res == R.drawable.icon3d_dark_search || res == R.drawable.icon3d_dark_refresh
                || res == R.drawable.icon3d_dark_theme || res == R.drawable.icon3d_dark_zoom
                || res == R.drawable.icon3d_dark_coin || res == R.drawable.icon3d_dark_sales
                || res == R.drawable.icon3d_dark_purchase || res == R.drawable.icon3d_dark_customers
                || res == R.drawable.icon3d_dark_home || res == R.drawable.icon3d_dark_settings
                || res == R.drawable.icon3d_dark_assistant
                || res == R.drawable.icon3d_dark_tag || res == R.drawable.icon3d_light_tag
                || res == R.drawable.icon3d_dark_cash_in || res == R.drawable.icon3d_dark_cash_out || res == R.drawable.icon3d_dark_cheque || res == R.drawable.icon3d_dark_inventory || res == R.drawable.icon3d_dark_reports || res == R.drawable.icon3d_dark_account || res == R.drawable.icon3d_dark_products || res == R.drawable.icon3d_dark_more || res == R.drawable.icon3d_dark_dues
                || res == R.drawable.icon3d_alert || res == R.drawable.icon3d_emerald_alert;
    }

    /** 1.0 normal, 1.3 large-text mode (applied in Kit.text). */
    public static float fontScale() { return fontScale; }

    /** Width-independent legacy multiplier; retained for callers without adding screen-width enlargement. */
    public static float typeScale() { return typeScale; }

    /** Legacy compatibility hook: seasonal themes are gone; the three permanent looks remain. */
    public static String seasonGlyph(android.content.Context c) { return ""; }

    public static void init(Context c) {
        android.util.DisplayMetrics dm0 = c.getResources().getDisplayMetrics();
        density = dm0.density;
        // Do not inflate type just because a phone has a wider screen: long Persian labels
        // can overflow when width-based growth stacks on top of accessibility/in-app zoom.
        typeScale = 1f;
        try {
            regular = Typeface.createFromAsset(c.getAssets(), "fonts/Vazirmatn-Regular.ttf");
            bold = Typeface.createFromAsset(c.getAssets(), "fonts/Vazirmatn-Bold.ttf");
        } catch (Exception ignored) {
            regular = Typeface.DEFAULT;
            bold = Typeface.DEFAULT_BOLD;
        }
        apply(c);
    }

    /** Re-read theme settings and repaint the whole palette. Call before any render. */
    public static void apply(Context c) {
        appCtx = c.getApplicationContext();
        Settings s = new Settings(c);
        String tm = s.themeMode();
        meelano = "meelano".equals(tm);
        light = "light".equals(tm);
        DARK = !light;
        int zi = 1;
        try {
            zi = s.zoomIdx();
            if (s.bigFont()) zi = 3;
        } catch (Exception ignored) { Diag.ignored("Theme:154", ignored); }
        fontScale = zi == 0 ? 0.9f : zi == 2 ? 1.15f : zi == 3 ? 1.3f : 1f;
        if (meelano) {
            // Signature brand skin: deep emerald surfaces, readable mint controls, and champagne detail.
            BG = DesignTokens.NIGHT_BG;
            SURFACE = DesignTokens.NIGHT_SURFACE;
            SURFACE2 = DesignTokens.NIGHT_PAPER;
            GOLD = DesignTokens.APP_DARK_ACCENT;
            GOLD_SOFT = DesignTokens.GOLD_LIGHT;
            TEXT = DesignTokens.NIGHT_TEXT;
            MUTED = DesignTokens.NIGHT_MUTED;
            SUCCESS = 0xFF55C98F;
            DANGER = 0xFFF87171;
            WARNING = 0xFFFBBF24;
            INFO = 0xFF60A5FA;
            VIOLET = 0xFFB19CFF;
            STEEL = DesignTokens.APP_DARK_STEEL;
        } else if (light) {
            // «ایوری و زمرد»: ivory base, deep emerald accent, antique-gold ornaments.
            // The ivory skin pairs this palette with a light canvas and emerald accents.
            // Reference mockup: ivory silk, emerald panels, gold rims. Text pairs stay ≥4.5:1.
            BG = 0xFFFBF6EA;
            SURFACE = 0xFFFFFFFF;
            SURFACE2 = 0xFFF4ECD6;
            GOLD = 0xFF0F5B45;
            GOLD_SOFT = 0xFF8A6418;
            TEXT = 0xFF0E1F1A;
            MUTED = 0xFF5B6B66;
            SUCCESS = 0xFF15803D;
            DANGER = 0xFFB3261E;
            WARNING = 0xFF9A5B00;
            INFO = 0xFF2D6A5A;
            VIOLET = 0xFF8A6418;
            STEEL = 0xFF546177;
        } else {
            // «ابسیدین و طلا»: near-black obsidian surfaces, glass cards and a bright polished gold.
            BG = 0xFF07090E;
            SURFACE = 0xFF0E121A;
            SURFACE2 = 0xFF161B26;
            // Brighter, more luminous gold so every accent reads clearly on the obsidian surfaces.
            GOLD = 0xFFFFD45C;
            GOLD_SOFT = 0xFFFFEDB0;
            TEXT = 0xFFFAF6EC;
            MUTED = 0xFF9AA3B5;
            SUCCESS = 0xFF34D399;
            DANGER = 0xFFF87171;
            WARNING = 0xFFFBBF24;
            INFO = 0xFF60A5FA;
            VIOLET = 0xFF9A7BFF;
            STEEL = 0xFF7C8DA6;
        }
    }

    /** Shared branded backdrop for license and login screens. */
    public static GradientDrawable backdrop() {
        int glow = light ? alpha(GOLD, 52) : alpha(GOLD, 40);
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{glow, BG});
    }

    /** Choose the foreground with the stronger contrast against an accent surface. */
    public static int onAccent(int background) {
        return darkAccentInk(background) ? ACCENT_INK : ACCENT_PAPER;
    }

    /** Text color readable on the current accent. */
    public static int onAccent() {
        return onAccent(GOLD);
    }

    /** Conservative WCAG-style luminance split for the light and dark accent inks. */
    public static boolean darkAccentInk(int background) {
        return Color.luminance(background) >= 0.195f;
    }

    /** Active tab glyph uses the skin's accessible accent on a quiet translucent selection capsule. */
    public static int selectedNavInk() {
        return GOLD;
    }

    public static int dp(float v) {
        return Math.round(v * density);
    }

    public static Typeface face(boolean isBold) {
        if (isBold) return bold == null ? Typeface.DEFAULT_BOLD : bold;
        return regular == null ? Typeface.DEFAULT : regular;
    }

    public static int alpha(int color, int a) {
        return Color.argb(Math.max(0, Math.min(255, a)), Color.red(color), Color.green(color), Color.blue(color));
    }

    /** Mix color toward white (amt 0..1) or black (amt -1..0). */
    public static int shade(int color, float amt) {
        float r = Color.red(color), g = Color.green(color), b = Color.blue(color);
        if (amt >= 0) {
            r += (255 - r) * amt;
            g += (255 - g) * amt;
            b += (255 - b) * amt;
        } else {
            r *= (1 + amt);
            g *= (1 + amt);
            b *= (1 + amt);
        }
        return Color.rgb(Math.round(r), Math.round(g), Math.round(b));
    }

    // ---------------- system bars ----------------
    /** Dark system-bar icons on light skins (time, battery, nav keys); light icons on dark skins. */
    public static void lightBars(android.view.Window w) {
        try {
            android.view.View dv = w.getDecorView();
            int vis = dv.getSystemUiVisibility();
            if (light) vis |= android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else vis &= ~android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            dv.setSystemUiVisibility(vis);
        } catch (Exception ignored) { }
    }

    public static int statusBar() {
        return light || meelano ? BG : 0xFF0B1016;
    }

    /** Match system navigation chrome to the active branded surface. */
    public static int navBar() {
        return light ? 0xFFF2EFE7 : meelano ? BG : 0xFF07090E;
    }

    // ---------------- drawable factories ----------------
    private static GradientDrawable base(int fill, float radiusDp, int strokePx, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radiusDp));
        if (strokePx > 0) d.setStroke(strokePx, strokeColor);
        return d;
    }

    /** Quiet elevation: separation should come from spacing and surface tone, not stacked shadows. */
    public static float cardElevation() {
        return dp(light ? 2 : 3);
    }

    /** Applies one restrained ambient shadow; the brand accent is reserved for content, not shadows. */
    public static void lift(android.view.View v, float elevationPx) {
        v.setElevation(elevationPx);
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            try {
                v.setOutlineAmbientShadowColor(light ? 0x22000000 : 0x70000000);
                v.setOutlineSpotShadowColor(light ? 0x18000000 : 0x30000000);
            } catch (Exception ignored) { Diag.ignored("Theme:lift", ignored); }
        }
    }

    /** Decorative glass surface for focused onboarding panels; data cards use the quiet shared card material. */
    public static android.graphics.drawable.Drawable glass(int top, int bottom, float radiusDp, int edgeAlpha) {
        GradientDrawable body = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        body.setCornerRadius(dp(radiusDp));
        body.setStroke(dp(1), alpha(GOLD, edgeAlpha));
        GradientDrawable sheen = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{alpha(0xFFFFFFFF, light ? 44 : 14), 0x00FFFFFF});
        sheen.setCornerRadius(dp(radiusDp));
        return new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{body, sheen});
    }

    /** Standard glass card: translucent navy (or ivory) body with a top sheen and gold edge. */
    private static android.graphics.Bitmap paperGrain;

    /**
     * Brand-neutral screen backdrop. Obsidian and emerald use a restrained accent glow;
     * ivory keeps a very faint repeating linen grain to soften large light surfaces.
     */
    public static android.graphics.drawable.Drawable background() {
        return backgroundBase();
    }

    private static android.graphics.drawable.Drawable backgroundBase() {
        android.graphics.drawable.ColorDrawable base = new android.graphics.drawable.ColorDrawable(BG);
        if (!light) {
            // Obsidian screen with a soft gold light from the top-left corner, as in the reference.
            try {
                GradientDrawable glow = new GradientDrawable();
                glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
                glow.setColors(new int[]{alpha(GOLD, 18), alpha(GOLD, 0)});
                glow.setGradientCenter(0.06f, 0.02f);
                glow.setGradientRadius(dp(460));
                return new android.graphics.drawable.LayerDrawable(
                        new android.graphics.drawable.Drawable[]{base, glow});
            } catch (Exception e) {
                return base;
            }
        }
        try {
            if (paperGrain == null) {
                int size = 96;
                paperGrain = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
                java.util.Random rnd = new java.util.Random(7);
                for (int y = 0; y < size; y++)
                    for (int x = 0; x < size; x++) {
                        // Fine horizontal and vertical fibres, very low alpha.
                        int fibre = ((x % 3 == 0) || (y % 4 == 0)) ? 5 : 0;
                        int a = Math.min(9, fibre + rnd.nextInt(4));
                        paperGrain.setPixel(x, y, (a << 24) | 0x5A4A2A);
                    }
            }
            android.graphics.drawable.BitmapDrawable tile = new android.graphics.drawable.BitmapDrawable(
                    null, paperGrain);
            tile.setTileModeXY(android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT);
            return new android.graphics.drawable.LayerDrawable(
                    new android.graphics.drawable.Drawable[]{base, tile});
        } catch (Exception e) {
            return base;
        }
    }

    private static int surfaceOutline() {
        if (meelano) return DesignTokens.APP_DARK_BORDER;
        return light ? 0xFFE2DED5 : 0xFF2A313B;
    }

    /** Standard data card: one neutral surface, a fine border, and no competing gold frame. */
    public static android.graphics.drawable.Drawable card() {
        int top;
        int bottom;
        if (light) {
            top = 0xFFFFFFFF;
            bottom = 0xFFFCFAF5;
        } else {
            top = SURFACE;
            bottom = shade(SURFACE, -0.035f);
        }
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        d.setCornerRadius(dp(18));
        d.setStroke(dp(1), surfaceOutline());
        return d;
    }

    /** Semantic card: a very light tint plus one quiet outline; text remains on the shared surface. */
    public static GradientDrawable cardAccent(int accent) {
        int fill = DesignTokens.mix(SURFACE, accent, light ? 0.045f : 0.075f);
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{fill, SURFACE});
        d.setCornerRadius(dp(18));
        d.setStroke(dp(1), alpha(accent, light ? 58 : 64));
        return d;
    }

    /** Compact page hero: the brand hue is a wash, never a large saturated block. */
    public static GradientDrawable hero(int accent) {
        int fill = DesignTokens.mix(SURFACE, accent, light ? 0.035f : 0.10f);
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{fill, SURFACE});
        d.setCornerRadius(dp(18));
        d.setStroke(dp(1), DesignTokens.mix(surfaceOutline(), accent, light ? 0.20f : 0.22f));
        return d;
    }

    /** Executive dashboard hero: a restrained brand wash with a fine accent-blended edge. */
    public static android.graphics.drawable.Drawable executiveHero() {
        int fill = DesignTokens.mix(SURFACE, GOLD, light ? 0.08f : 0.13f);
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{fill, SURFACE});
        d.setCornerRadius(dp(22));
        d.setStroke(dp(1), DesignTokens.mix(surfaceOutline(), GOLD, 0.20f));
        return d;
    }

    /** Selected destination on the bottom dock: one soft capsule, without a second badge/underline. */
    public static GradientDrawable bottomNavSelected() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{alpha(GOLD, 24), alpha(GOLD, 12)});
        d.setCornerRadius(dp(18));
        d.setStroke(dp(1), alpha(GOLD, 44));
        return d;
    }

    /** KPI tile background: color is a cue, not a full-strength colored card. */
    public static GradientDrawable kpi(int accent) {
        int tint = DesignTokens.mix(SURFACE, accent, light ? 0.035f : 0.055f);
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{tint, SURFACE});
        d.setCornerRadius(dp(16));
        d.setStroke(dp(1), surfaceOutline());
        return d;
    }

    /** Primary button gradient, toned toward a high-contrast ink/paper foreground. */
    public static GradientDrawable goldButton() {
        boolean darkInk = darkAccentInk(GOLD);
        float direction = darkInk ? 1f : -1f;
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{shade(GOLD, direction * 0.14f),
                        shade(GOLD, direction * 0.02f),
                        shade(GOLD, direction * -0.08f)});
        d.setCornerRadius(dp(18));
        d.setStroke(dp(1), alpha(ACCENT_PAPER, 110));
        return d;
    }

    /** Controlled rose-gold for the primary start CTA (v34). */
    public static final int ROSE = 0xFFC2527E;

    /** Primary start button: brand-tuned gradient with contrast-safe text. */
    public static GradientDrawable startButton() {
        if (meelano) {
            GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{shade(GOLD, 0.10f), GOLD, shade(GOLD, -0.18f)});
            d.setCornerRadius(dp(18));
            d.setStroke(dp(1), alpha(ACCENT_PAPER, 110));
            return d;
        }
        boolean darkInk = darkAccentInk(GOLD);
        int gold = shade(GOLD, darkInk ? 0.04f : -0.08f);
        int rose = shade(ROSE, darkInk ? 0.22f : -0.18f);
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{shade(gold, 0.10f), gold, rose});
        d.setCornerRadius(dp(18));
        d.setStroke(dp(1), alpha(ACCENT_PAPER, 110));
        return d;
    }

    /** Luxury field background with a real focus ring (v34). */
    public static android.graphics.drawable.StateListDrawable fieldBg() {
        GradientDrawable normal = base(SURFACE2, 14, dp(1), surfaceOutline());
        GradientDrawable focused = base(SURFACE2, 14, dp(2), GOLD);
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, focused);
        s.addState(new int[]{}, normal);
        return s;
    }

    /** Field background in the error state (v34). */
    public static GradientDrawable fieldBgError() {
        return base(SURFACE2, 14, dp(2), DANGER);
    }

    /** The one back button used on every screen: accent-gradient capsule with a light rim. */
    public static GradientDrawable backPill() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{shade(GOLD, 0.08f), GOLD, shade(GOLD, -0.22f)});
        d.setCornerRadius(dp(30));
        d.setStroke(dp(1), alpha(0xFFFFFFFF, light ? 150 : 90));
        return d;
    }

    /**
     * Wraps a button background with pressed and disabled states. The shape and colours stay the
     * same; pressed is a little softer and disabled is dimmed, so the state is visible at a glance.
     */
    public static android.graphics.drawable.Drawable stated(GradientDrawable normal) {
        android.graphics.drawable.Drawable.ConstantState cs = normal.getConstantState();
        if (cs == null) return normal;
        GradientDrawable pressed = (GradientDrawable) cs.newDrawable().mutate();
        pressed.setAlpha(205);
        GradientDrawable disabled = (GradientDrawable) cs.newDrawable().mutate();
        disabled.setAlpha(105);
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        s.addState(new int[]{-android.R.attr.state_enabled}, disabled);
        s.addState(new int[]{android.R.attr.state_pressed}, pressed);
        s.addState(new int[]{}, normal);
        return s;
    }

    public static GradientDrawable ghostButton(int accent) {
        return base(alpha(accent, light ? 12 : 18), 14, dp(1), alpha(accent, light ? 76 : 64));
    }

    public static GradientDrawable chip(boolean selected, int accent) {
        if (selected) {
            float relief = darkAccentInk(accent) ? 0.05f : -0.05f;
            GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{shade(accent, relief), accent});
            d.setCornerRadius(dp(999));
            d.setStroke(dp(1), alpha(onAccent(accent), 72));
            return d;
        }
        return base(SURFACE2, 999, dp(1), surfaceOutline());
    }

    public static GradientDrawable pill(int color) {
        return base(alpha(color, light ? 16 : 22), 999, dp(1), alpha(color, 76));
    }

    public static GradientDrawable searchBar() {
        return base(light ? 0xFFFFFFFF : SURFACE2, 14, dp(1), surfaceOutline());
    }

    /** Semi-transparent glyph capsule for secondary icons. */
    public static GradientDrawable avatar(int color) {
        int sourceAlpha = Color.alpha(color);
        int endAlpha = Math.round(sourceAlpha * 0.72f);
        int edgeAlpha = Math.min(light ? 110 : 90, sourceAlpha + 48);
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{color, alpha(color, endAlpha)});
        d.setCornerRadius(dp(999));
        d.setStroke(dp(1), alpha(color, edgeAlpha));
        return d;
    }

    /** Opaque accent capsule with both gradient stops matched to its foreground. */
    public static GradientDrawable accentAvatar(int accent) {
        float relief = darkAccentInk(accent) ? 0.08f : -0.08f;
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{accent, shade(accent, relief)});
        d.setCornerRadius(dp(999));
        d.setStroke(dp(1), alpha(onAccent(accent), 86));
        return d;
    }

    /** Header tools share a quiet surface; active color belongs to the selected control only. */
    public static android.graphics.drawable.Drawable toolbarPanel() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                light ? new int[]{0xFFFFFFFF, 0xFFFCFAF6}
                        : new int[]{SURFACE, shade(SURFACE, -0.025f)});
        d.setCornerRadius(dp(16));
        d.setStroke(dp(1), surfaceOutline());
        return d;
    }



    public static GradientDrawable bottomBar() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{light ? 0xFFFFFFFF : SURFACE, light ? 0xFFFAF8F2 : shade(SURFACE, -0.04f)});
        float r = dp(18);
        d.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        d.setStroke(dp(1), surfaceOutline());
        return d;
    }

    public static GradientDrawable dialogBg() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{shade(SURFACE, light ? 0.015f : 0.04f), SURFACE});
        d.setCornerRadius(dp(22));
        d.setStroke(dp(1), surfaceOutline());
        return d;
    }

    /** Quiet table surface for the MEELANO executive-emerald skin. */
    public static GradientDrawable brandTablePanel() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{SURFACE, shade(SURFACE, -0.04f)});
        d.setCornerRadius(dp(18));
        d.setStroke(dp(1), surfaceOutline());
        return d;
    }

    /** Deep emerald table header with a restrained champagne hairline. */
    public static GradientDrawable brandTableHeader() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{DesignTokens.EMERALD_DEEP, DesignTokens.EMERALD, DesignTokens.EMERALD_DEEP});
        d.setCornerRadius(dp(12));
        d.setStroke(dp(1), alpha(DesignTokens.GOLD, 100));
        return d;
    }

    public static GradientDrawable tableHeader() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{alpha(GOLD, light ? 90 : 60), alpha(GOLD, light ? 40 : 26)});
        d.setCornerRadius(dp(12));
        return d;
    }

    /** Color-dot swatch for the theme picker. */
    public static GradientDrawable swatch(int color, boolean selected) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{color, shade(color, -0.22f)});
        d.setCornerRadius(dp(999));
        if (selected) d.setStroke(dp(3), TEXT);
        return d;
    }

    public static void pressable(View v) {
        v.setClickable(true);
        v.setFocusable(true);
        int minTapHeight = dp(TOUCH_TARGET_DP);
        if (v.getMinimumHeight() < minTapHeight) v.setMinimumHeight(minTapHeight);
        // Micro-interaction: a soft press-in, a spring back, and a light haptic tick on release.
        // Returns false so clicks and scrolling behave exactly as before.
        try {
            v.setOnTouchListener((view, ev) -> {
                boolean motion = Ui.motionOk(view.getContext());
                switch (ev.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        if (motion) view.animate().scaleX(0.975f).scaleY(0.975f).setDuration(110).start();
                        break;
                    case android.view.MotionEvent.ACTION_UP:
                        if (motion) view.animate().scaleX(1f).scaleY(1f).setDuration(260)
                                .setInterpolator(new android.view.animation.OvershootInterpolator(1.3f)).start();
                        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                        break;
                    case android.view.MotionEvent.ACTION_CANCEL:
                        if (motion) view.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
                        break;
                    default:
                        break;
                }
                return false;
            });
        } catch (Exception ignored) { Diag.ignored("Theme:press", ignored); }
        try {
            // Never nest ripples: repaint passes (e.g. the bottom bar) call this repeatedly.
            if (v.getBackground() instanceof android.graphics.drawable.RippleDrawable) return;
            // Touch feedback: wrap the current background in a ripple (minSdk 26, always available).
            android.graphics.drawable.Drawable bg = v.getBackground();
            android.content.res.ColorStateList csl =
                    android.content.res.ColorStateList.valueOf(alpha(TEXT, 64));
            android.graphics.drawable.Drawable mask =
                    bg == null ? new android.graphics.drawable.ColorDrawable(0xFFFFFFFF) : null;
            v.setBackground(new android.graphics.drawable.RippleDrawable(csl, bg, mask));
        } catch (Exception ignored) { Diag.ignored("Theme:491", ignored); }
    }
}
