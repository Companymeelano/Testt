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
 * Luxury theme engine: two skins («Midnight Gold» dark, «Ivory Royal» light)
 * × six accent colors, applied to the WHOLE app at runtime.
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
    /** Current accent (gold by default). */
    public static int GOLD = 0xFFD9AE5A;
    /** Current accent, soft variant (readable on the background). */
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
    /** تم لاکچری جهانی «Imperial Velvet» — جایگزین تم آجیل: مخمل سلطنتی، طلای سه‌بعدی، قابل استفاده در هر پخش. */
    private static boolean nuts = false;
    public static boolean isNuts() { return nuts; }
    /** نام جدید برای تم لاکچری (سازگار با «nuts» قدیمی). */
    public static boolean isLuxury() { return nuts; }

    /** MEELANO crest: در تم لاکچری از نشان کلاسیک سه‌بعدی طلایی استفاده می‌شود (جهانی). */
    public static int logoRes() { return R.drawable.meelano_3d; }
    /** Application context, used only to load the light skin artwork. */
    private static Context appCtx;
    /** Mirror of !light for call sites (charts, tables). */
    public static boolean DARK = true;
    private static float fontScale = 1f;
    private static float density = 3f;
    /**
     * Type grows slightly with the screen so labels are not lost on the large, dense
     * displays of high-end phones - a 13sp line that reads fine on a 5" screen looks lost on
     * a 6.8" one. Only type is scaled; layout metrics stay in plain dp so nothing can
     * overflow horizontally.
     */
    private static float typeScale = 1f;
    private static Typeface regular;
    private static Typeface bold;

    /** Deep ink and warm ivory chosen to keep accent controls legible in both skins. */
    private static final int ACCENT_INK = 0xFF111827;
    private static final int ACCENT_PAPER = 0xFFFFFCF5;

    public static boolean isLight() { return light; }

    /**
     * Rendered 3D gold icons replace the flat vector glyphs in both skins. Returns the drawable to
     * show for a vector glyph id.
     */
    /** تم لاکچری همیشه از ست طلای سه‌بعدی جهانی استفاده می‌کند (نه زمردی اختصاصی آجیل). */
    public static final boolean NUT_MEDALLIONS = false;

    /** Nut-theme medallion icons (emerald medallion, gold rim) for the main sections; 0 = none. */
    private static int medal(int vector) {
        if (vector == R.drawable.mi_home) return R.drawable.icon3d_medal_home;
        if (vector == R.drawable.mi_group) return R.drawable.icon3d_medal_customers;
        if (vector == R.drawable.mi_inventory_2) return R.drawable.icon3d_medal_inventory;
        if (vector == R.drawable.mi_grid_view) return R.drawable.icon3d_medal_products;
        if (vector == R.drawable.mi_bar_chart) return R.drawable.icon3d_medal_reports;
        if (vector == R.drawable.mi_settings) return R.drawable.icon3d_medal_settings;
        if (vector == R.drawable.mi_search) return R.drawable.icon3d_medal_search;
        if (vector == R.drawable.mi_cheque) return R.drawable.icon3d_medal_cheque;
        if (vector == R.drawable.mi_calendar_month) return R.drawable.icon3d_medal_dues;
        if (vector == R.drawable.mi_person) return R.drawable.icon3d_medal_account;
        if (vector == R.drawable.mi_refresh) return R.drawable.icon3d_medal_refresh;
        if (vector == R.drawable.mi_contrast) return R.drawable.icon3d_medal_theme;
        if (vector == R.drawable.mi_zoom) return R.drawable.icon3d_medal_zoom;
        if (vector == R.drawable.mi_star_shine) return R.drawable.icon3d_medal_assistant;
        if (vector == R.drawable.mi_widgets) return R.drawable.icon3d_medal_more;
        if (vector == R.drawable.mi_diamond) return R.drawable.icon3d_medal_goldbar;
        if (vector == R.drawable.mi_trending_up) return R.drawable.icon3d_medal_dollar;
        return 0;
    }

    /** تم لاکچری جهانی: همیشه ست طلای سه‌بعدی — بدون تبدیل زمردی. */
    public static int chrome3d(int vector) { return icon3d(vector); }

    /** برای سازگاری: در تم لاکچری همان آیکون طلایی برگردانده می‌شود. */
    public static int emerald3d(int vector) { return icon3d(vector); }

    public static int icon3d(int vector) {
        if (NUT_MEDALLIONS && nuts) {
            int m = medal(vector);
            if (m != 0) return m;
        }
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
        if (!light) {
            // Dark skin: icons rendered on black, with a brighter gold glow.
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
        if (vector == R.drawable.mi_sell) return light ? R.drawable.icon3d_light_tag : R.drawable.icon3d_dark_tag;
        if (vector == R.drawable.mi_point_of_sale) return nuts ? R.drawable.icon3d_medal_sales : R.drawable.icon3d_sales;
        if (vector == R.drawable.mi_shopping_cart) return nuts ? R.drawable.icon3d_medal_purchase : R.drawable.icon3d_purchase;
        if (vector == R.drawable.mi_receipt_long) return nuts ? R.drawable.icon3d_medal_cash_in : R.drawable.icon3d_cash_in;
        if (vector == R.drawable.mi_payments) return nuts ? R.drawable.icon3d_medal_cash_out : R.drawable.icon3d_cash_out;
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
        // The emerald set is the nut theme's own 3D artwork. It is produced by chrome3d(),
        // so it must be recognised as 3D as well - otherwise it would be tinted like a flat
        // glyph and lose the colour of the skin it belongs to.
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
        return res == R.drawable.icon3d_nut_theme || res == R.drawable.icon3d_production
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

    /** Screen-aware type multiplier (1.00 on small phones, up to 1.18 on large ones). */
    public static float typeScale() { return typeScale; }

    /** Legacy compatibility hook: seasonal themes are gone; the three permanent looks remain. */
    public static String seasonGlyph(android.content.Context c) { return ""; }

    public static void init(Context c) {
        android.util.DisplayMetrics dm0 = c.getResources().getDisplayMetrics();
        density = dm0.density;
        float wDp = density > 0 ? dm0.widthPixels / density : 360f;
        typeScale = wDp < 380f ? 1.00f : wDp < 440f ? 1.06f : wDp < 520f ? 1.12f : 1.18f;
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
        nuts = "nuts".equals(tm) || "luxury".equals(tm) || "velvet".equals(tm) || "royal".equals(tm);
        light = "light".equals(tm);
        DARK = !light;
        int zi = 1;
        try {
            zi = s.zoomIdx();
            if (s.bigFont()) zi = 3;
        } catch (Exception ignored) { Diag.ignored("Theme:154", ignored); }
        fontScale = zi == 0 ? 0.9f : zi == 2 ? 1.15f : zi == 3 ? 1.3f : 1f;
        // سه تم جهانی: Imperial Velvet 2.0 — مخمل سلطنتی فوق لاکچری، طلای 4K، قابل استفاده در هر پخش
        if (nuts) {
            BG = 0xFF060714; // عمیق‌تر و لوکس‌تر
            SURFACE = 0xFF13101F; // شیشه مخملی
            SURFACE2 = 0xFF1C1830; // لایه دوم
            GOLD = 0xFFFFD86B; // طلای براق 4K با درخشش بیشتر
            GOLD_SOFT = 0xFFFFE8A8; // شامپاین ابریشمی
            TEXT = 0xFFFFFBF0; // صدفی لوکس
            MUTED = 0xFFB7A9CC; // یاسی مخملی
            SUCCESS = 0xFF46E48A;
            DANGER = 0xFFFF6B8A;
            WARNING = 0xFFFFC94D;
            INFO = 0xFF7CCFFF;
            VIOLET = 0xFFB8A5FF;
            STEEL = 0xFF8B9AB3;
        } else if (light) {
            // Pearl Royal Light — پیش‌فرض لاکچری روشن: مرواریدی با طلای ورقه‌ای
            BG = 0xFFFFF8EE;
            SURFACE = 0xFFFFFFFF;
            SURFACE2 = 0xFFF0E6CC;
            GOLD = 0xFFB78A1F;
            GOLD_SOFT = 0xFFD4A84B;
            TEXT = 0xFF1E1607;
            MUTED = 0xFF7A6B4A;
            SUCCESS = 0xFF0F7A3A;
            DANGER = 0xFFC0392B;
            WARNING = 0xFF8A5A00;
            INFO = 0xFF1A6B5A;
            VIOLET = 0xFF6B3FA0;
            STEEL = 0xFF8A7D6B;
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

    /**
     * Shared page backdrop: هر سه تم جهانی با گرادیان لوکس اختصاصی
     */
    public static GradientDrawable backdrop() {
        if (nuts) {
            // Imperial Velvet: مخمل سلطنتی — طلای تابان از بالا + ته‌رنگ بادمجانی عمیق
            return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0xFF2A1E3A, 0xFF1A1230, BG});
        }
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

    /** Foreground for the selected navigation capsule (neutral in light mode). */
    public static int selectedNavInk() {
        return light ? GOLD : onAccent(GOLD);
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
        return light ? 0xFFFFFFFF : 0xFF0F172A;
    }

    /** Navigation-bar color: champagne in light mode so the dark system keys stay visible. */
    public static int navBar() {
        return light ? 0xFFE4EEE9 : 0xFF07090E;
    }

    // ---------------- drawable factories ----------------
    private static GradientDrawable base(int fill, float radiusDp, int strokePx, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radiusDp));
        if (strokePx > 0) d.setStroke(strokePx, strokeColor);
        return d;
    }

    /** Elevation for cards: deeper in dark mode, where the gold glow carries the depth. */
    public static float cardElevation() {
        return dp(light ? 5 : 14);
    }

    /**
     * Applies elevation and, on Android 9+, a tinted shadow: a soft black ambient shadow plus a
     * faint gold spot-glow on dark, so raised cards read as lit objects rather than grey boxes.
     */
    public static void lift(android.view.View v, float elevationPx) {
        v.setElevation(elevationPx);
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            try {
                v.setOutlineAmbientShadowColor(light ? 0x2A3A2A10 : 0xCC000000);
                v.setOutlineSpotShadowColor(light ? 0x40103A30 : alpha(GOLD, 120));
            } catch (Exception ignored) { Diag.ignored("Theme:lift", ignored); }
        }
    }

    /**
     * Glass surface — لاکچری 2.0: شیشه کریستالی با هایلایت ابریشمی و لبه طلای براق
     */
    public static android.graphics.drawable.Drawable glass(int top, int bottom, float radiusDp, int edgeAlpha) {
        GradientDrawable body = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        body.setCornerRadius(dp(radiusDp));
        body.setStroke(dp(1.2f), alpha(GOLD, edgeAlpha));
        GradientDrawable sheen = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{alpha(0xFFFFFFFF, light ? 160 : 28), alpha(0xFFFFFFFF, light ? 40 : 8), 0x00FFFFFF});
        sheen.setCornerRadius(dp(radiusDp));
        GradientDrawable rim = new GradientDrawable();
        rim.setCornerRadius(dp(radiusDp));
        rim.setStroke(dp(0.6f), alpha(GOLD, Math.min(255, edgeAlpha + 25)));
        return new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{body, sheen, rim});
    }

    /** Ultra luxury micro-texture overlay for velvet depth */
    private static android.graphics.Bitmap velvetGrain;
    /** Standard glass card: translucent navy (or ivory) body with a top sheen and gold edge. */
    private static android.graphics.Bitmap paperGrain;

    /**
     * Screen background. Dark theme: the flat night colour. Light theme: ivory with a very
     * faint, repeating linen grain (a few percent alpha), so large cream areas feel like
     * paper instead of a flat digital fill. The grain tile is generated once and cached.
     */
    /** بک‌گراند لاکچری جهانی: هر تم افکت نوری هماهنگ خود را دارد — بدون وابستگی به آجیل. */
    public static android.graphics.drawable.Drawable background() {
        android.graphics.drawable.Drawable base = backgroundBase();
        if (!nuts) return base;
        try {
            android.graphics.drawable.Drawable luxe = luxuryGlow();
            android.graphics.drawable.Drawable grain = velvetTexture();
            return new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{base, luxe, grain});
        } catch (Exception e) { return base; }
    }

    private static android.graphics.drawable.Drawable luxuryGlow() {
        try {
            GradientDrawable gold = new GradientDrawable();
            gold.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            gold.setColors(new int[]{alpha(GOLD, 42), alpha(0xFFC9A44A, 14), alpha(GOLD, 0)});
            gold.setGradientCenter(0.12f, 0.04f);
            gold.setGradientRadius(dp(620));
            GradientDrawable plum = new GradientDrawable();
            plum.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            plum.setColors(new int[]{alpha(0xFF7C3AED, 28), alpha(0xFF4C1D95, 12), alpha(0xFF7C3AED, 0)});
            plum.setGradientCenter(0.88f, 0.92f);
            plum.setGradientRadius(dp(560));
            GradientDrawable center = new GradientDrawable();
            center.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            center.setColors(new int[]{alpha(0xFF1A1030, 50), alpha(0xFF060714, 0)});
            center.setGradientCenter(0.5f, 0.5f);
            center.setGradientRadius(dp(900));
            return new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{center, gold, plum});
        } catch (Exception e) { return new android.graphics.drawable.ColorDrawable(0x00000000); }
    }

    private static android.graphics.drawable.Drawable velvetTexture() {
        try {
            if (velvetGrain == null) {
                int s = 120;
                velvetGrain = android.graphics.Bitmap.createBitmap(s, s, android.graphics.Bitmap.Config.ARGB_8888);
                java.util.Random rnd = new java.util.Random(42);
                for (int y = 0; y < s; y++) for (int x = 0; x < s; x++) {
                    int a = rnd.nextInt(7);
                    if (x % 5 == 0 && y % 3 == 0) a += 3;
                    velvetGrain.setPixel(x, y, (Math.min(10, a) << 24) | 0xC9A44A);
                }
            }
            android.graphics.drawable.BitmapDrawable td = new android.graphics.drawable.BitmapDrawable(null, velvetGrain);
            td.setTileModeXY(android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT);
            td.setAlpha(18);
            return td;
        } catch (Exception e) { return new android.graphics.drawable.ColorDrawable(0x00000000); }
    }

    private static android.graphics.drawable.Drawable backgroundBase() {
        android.graphics.drawable.ColorDrawable base = new android.graphics.drawable.ColorDrawable(BG);
        if (nuts) {
            try {
                GradientDrawable glow = new GradientDrawable();
                glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
                glow.setColors(new int[]{alpha(GOLD, 32), alpha(0xFF6D28D9, 10), alpha(GOLD, 0)});
                glow.setGradientCenter(0.5f, 0.0f);
                glow.setGradientRadius(dp(600));
                return new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{base, glow});
            } catch (Exception e) { return base; }
        }
        if (light) {
            try {
                GradientDrawable glow = new GradientDrawable();
                glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
                glow.setColors(new int[]{alpha(GOLD, 22), alpha(GOLD, 0)});
                glow.setGradientCenter(0.5f, 0.08f);
                glow.setGradientRadius(dp(700));
                GradientDrawable vein = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                        new int[]{alpha(GOLD, 10), 0x00FFFFFF, alpha(GOLD, 8)});
                vein.setCornerRadius(0);
                return new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{base, glow, vein});
            } catch (Exception e) { return base; }
        }
        if (!light) {
            // Obsidian screen with a soft gold light from the top-left corner, as in the reference.
            try {
                GradientDrawable glow = new GradientDrawable();
                glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
                glow.setColors(new int[]{alpha(GOLD, 34), alpha(GOLD, 0)});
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

    public static android.graphics.drawable.Drawable card() {
        if (nuts) {
            // Imperial Velvet 2.0: شیشه مخمل فوق براق — هاله ابریشمی + لبه طلای 4K
            return glass(alpha(SURFACE, 242), alpha(0xFF0E0C1A, 225), 24, 135);
        }
        if (light) {
            return glass(0xFFFFFFFF, 0xFFFBF5E6, 24, 140);
        }
        return glass(alpha(SURFACE, 245), alpha(SURFACE, 220), 24, 100);
    }

    /** Card with an accent glow edge — لاکچری برجسته با گرادیان طلائی */
    public static GradientDrawable cardAccent(int accent) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{alpha(accent, light ? 38 : 52), alpha(accent, light ? 14 : 18), alpha(SURFACE, 250)});
        d.setCornerRadius(dp(22));
        d.setStroke(dp(1), alpha(accent, light ? 85 : 110));
        return d;
    }

    /** Hero header background — لاکچری با گرادیان 3-stop و حاشیه درخشان */
    public static GradientDrawable hero(int accent) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TR_BL,
                new int[]{alpha(accent, light ? 52 : 78), alpha(accent, light ? 20 : 28), alpha(SURFACE, 255)});
        d.setCornerRadius(dp(26));
        d.setStroke(dp(1), alpha(GOLD, light ? 110 : 135));
        return d;
    }

    /** Executive dashboard hero: لاکچری جهانی با هاله مخملی و درخشش سه‌بعدی */
    public static android.graphics.drawable.Drawable executiveHero() {
        int accent = GOLD;
        if (nuts) {
            android.graphics.drawable.Drawable base = glass(alpha(SURFACE, 248), alpha(0xFF120E22, 255), 28, 150);
            try {
                GradientDrawable inner = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{alpha(GOLD, 18), alpha(GOLD, 0)});
                inner.setCornerRadius(dp(28));
                return new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{base, inner});
            } catch (Exception e) { return base; }
        }
        if (light) {
            return glass(0xFFFFFFFF, 0xFFF4E7C8, 28, 220);
        }
        return glass(alpha(accent, 48), alpha(SURFACE, 250), 28, 155);
    }

    /** Selected destination on the premium bottom navigation rail. */
    public static GradientDrawable bottomNavSelected() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{alpha(GOLD, light ? 70 : 28), alpha(GOLD, light ? 40 : 12)});
        d.setCornerRadius(dp(20));
        d.setStroke(dp(1), alpha(GOLD, light ? 170 : 90));
        return d;
    }

    /** Active icon capsule in the bottom navigation. */
    public static GradientDrawable bottomNavIconSelected() {
        // Ivory Royal uses a neutral champagne capsule with the accent itself as
        // the foreground; Midnight Gold uses a luminous accent capsule and ink.
        // Three-stop gold: champagne highlight → accent → deep shade, with a bright rim.
        int[] colors = light
                ? new int[]{shade(SURFACE2, 0.05f), SURFACE2, shade(SURFACE2, -0.03f)}
                : new int[]{shade(GOLD, 0.22f), GOLD, shade(GOLD, -0.2f)};
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        d.setCornerRadius(dp(22));
        d.setStroke(dp(1), alpha(0xFFFFFFFF, light ? 110 : 120));
        return d;
    }

    /** Small active marker under each bottom-nav label. */
    public static GradientDrawable bottomNavMarker() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{shade(GOLD, -0.08f), GOLD, shade(GOLD, 0.20f)});
        d.setCornerRadius(dp(99));
        return d;
    }

    /** KPI tile background — Imperial Velvet 2.0: شیشه‌ای براق با گرادیان سه‌بعدی */
    public static GradientDrawable kpi(int accent) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                light ? new int[]{alpha(accent, 40), alpha(SURFACE, 255)}
                        : new int[]{alpha(accent, 52), alpha(SURFACE, 255), shade(SURFACE, -0.08f)});
        d.setCornerRadius(dp(22));
        d.setStroke(dp(1), alpha(accent, light ? 75 : 95));
        return d;
    }

    /** Primary button gradient — طلای 4K با درخشش سه‌بعدی */
    public static GradientDrawable goldButton() {
        boolean darkInk = darkAccentInk(GOLD);
        float direction = darkInk ? 1f : -1f;
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{shade(GOLD, direction * 0.20f),
                        GOLD,
                        shade(GOLD, direction * -0.14f)});
        d.setCornerRadius(dp(20));
        d.setStroke(dp(1), alpha(ACCENT_PAPER, 130));
        return d;
    }

    /** Controlled rose-gold for the primary start CTA (v34). */
    public static final int ROSE = 0xFFC2527E;

    /** Primary start button: طلای 4K مخملی با هایلایت ابریشمی */
    public static GradientDrawable startButton() {
        if (nuts) {
            GradientDrawable n = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0xFFFFE8A8, 0xFFFFD86B, 0xFFC9A44A, 0xFF9C7A28});
            n.setCornerRadius(dp(20));
            n.setStroke(dp(1), alpha(ACCENT_PAPER, 140));
            return n;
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
        GradientDrawable normal = base(SURFACE2, 16, dp(1), alpha(GOLD, light ? 70 : 46));
        GradientDrawable focused = base(SURFACE2, 16, dp(2), GOLD);
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, focused);
        s.addState(new int[]{}, normal);
        return s;
    }

    /** Field background in the error state (v34). */
    public static GradientDrawable fieldBgError() {
        return base(SURFACE2, 16, dp(2), DANGER);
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
        return base(alpha(accent, light ? 18 : 26), 16, dp(1), alpha(accent, light ? 130 : 110));
    }

    public static GradientDrawable chip(boolean selected, int accent) {
        if (selected) {
            float relief = darkAccentInk(accent) ? 0.08f : -0.08f;
            GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{accent, shade(accent, relief)});
            d.setCornerRadius(dp(999));
            d.setStroke(dp(1), alpha(onAccent(accent), 86));
            return d;
        }
        return base(alpha(SURFACE2, 255), 999, dp(1), alpha(accent, 70));
    }

    public static GradientDrawable pill(int color) {
        return base(alpha(color, light ? 22 : 30), 999, dp(1), alpha(color, 120));
    }

    public static GradientDrawable searchBar() {
        return base(SURFACE2, 16, dp(1), alpha(GOLD, light ? 70 : 46));
    }

    /** Semi-transparent glyph capsule for secondary icons. */
    public static GradientDrawable avatar(int color) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{color, alpha(color, 140)});
        d.setCornerRadius(dp(999));
        d.setStroke(dp(1), alpha(color, light ? 110 : 90));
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

    /** Header tool row: روشن لاکچری — شیشه مرواریدی با لبه طلائی ورقه‌ای */
    public static android.graphics.drawable.Drawable toolbarPanel() {
        if (!light) return ghostButton(GOLD);
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFFFFFFF, 0xFFFFF8EE});
        d.setCornerRadius(dp(20));
        d.setStroke(dp(1.2f), alpha(GOLD, 125));
        return d;
    }

    /** تم لاکچری: داک شناور مخمل سلطنتی با لبه طلایی لوکس */
    public static GradientDrawable navDock() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF1E1A2E, 0xFF15121E});
        d.setCornerRadius(dp(28));
        d.setStroke(dp(1.2f), alpha(GOLD, 155));
        return d;
    }

    /** داک پایین — لاکچری روشن: مرواریدی با لبه ورقه‌ای */
    public static GradientDrawable bottomBar() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                light ? new int[]{0xFFFFFFFF, 0xFFF6E6B8} : new int[]{0xFF0E121A, 0xFF07090E});
        float r = dp(24);
        d.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        d.setStroke(dp(1.2f), alpha(GOLD, light ? 155 : 130));
        return d;
    }

    /** داک روشن لاکچری با سایه طلائی برجسته */
    public static GradientDrawable lightLuxDock() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFFFFFFF, 0xFFFFF4E0});
        d.setCornerRadius(dp(28));
        d.setStroke(dp(1.2f), alpha(GOLD, 145));
        return d;
    }

    public static GradientDrawable dialogBg() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{shade(SURFACE, light ? 0.04f : 0.10f), SURFACE});
        d.setCornerRadius(dp(28));
        d.setStroke(dp(1.2f), alpha(GOLD, 115));
        return d;
    }

    /** پنل لاکچری جهانی: مخمل سلطنتی با لبه طلایی */
    public static GradientDrawable nutPanel() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF1E1A2E, 0xFF15121E});
        d.setCornerRadius(dp(20));
        d.setStroke(dp(1), alpha(GOLD, 120));
        return d;
    }

    /** هدر جدول لاکچری: سرمه‌ای-بادمجانی لوکس با لبه طلایی */
    public static GradientDrawable nutTableHeader() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF1A1030, 0xFF2A1E4A, 0xFF1A1030});
        d.setCornerRadius(dp(14));
        d.setStroke(dp(1), alpha(GOLD, 140));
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
