package ir.meelano.salesmanager;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Preview with server configuration only; business data and approvals are not yet connected. */
public final class MainActivity extends Activity {
    static final String PREFS_NAME = "sales_manager_connection";
    private boolean dark;
    private int bg, surface, ink, muted, edge, accent, gold;
    private Typeface regular, bold;
    private LinearLayout root, page, dock;
    private ScrollView scroll;
    private int current;
    private final String[] labels = {"خانه", "پیش‌فاکتورها", "ویزیتورها", "گزارش‌ها", "بیشتر"};
    private final int[] icons = {R.drawable.sales_logo, R.drawable.tool_invoice, R.drawable.tool_customer, R.drawable.tool_reports, R.drawable.tool_settings};

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        bg = Color.parseColor(dark ? "#081B16" : "#EDF7F1");
        surface = Color.parseColor(dark ? "#123027" : "#FFFFFF");
        ink = Color.parseColor(dark ? "#F0F8F3" : "#102E24");
        muted = Color.parseColor(dark ? "#B4CFC1" : "#4B6C5C");
        edge = Color.parseColor(dark ? "#315749" : "#C6DED0");
        accent = Color.parseColor(dark ? "#78D3A9" : "#087351");
        gold = Color.parseColor(dark ? "#E5C276" : "#806519");
        try { regular = Typeface.createFromAsset(getAssets(), "fonts/Vazirmatn-Regular.ttf"); bold = Typeface.createFromAsset(getAssets(), "fonts/Vazirmatn-Bold.ttf"); }
        catch (RuntimeException ex) { regular = Typeface.DEFAULT; bold = Typeface.DEFAULT_BOLD; }
        getWindow().setStatusBarColor(bg); getWindow().setNavigationBarColor(bg);
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); root.setBackgroundColor(bg);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(root);
        buildHeader();
        scroll = new ScrollView(this); scroll.setFillViewport(false); scroll.setClipToPadding(false); scroll.setPadding(dp(16), dp(8), dp(16), dp(12));
        page = column(); scroll.addView(page, new ScrollView.LayoutParams(-1, -2)); root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        dock = new LinearLayout(this); dock.setOrientation(LinearLayout.HORIZONTAL); dock.setGravity(Gravity.CENTER); dock.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); dock.setPadding(dp(5), dp(5), dp(5), dp(5)); dock.setBackground(box(surface, 22, edge));
        LinearLayout.LayoutParams dockLp = new LinearLayout.LayoutParams(-1, -2); dockLp.setMargins(dp(12), dp(2), dp(12), dp(10)); root.addView(dock, dockLp);
        current = state == null ? 0 : Math.max(0, Math.min(4, state.getInt("page", 0)));
        render();
    }

    @Override protected void onSaveInstanceState(Bundle state) { state.putInt("page", current); super.onSaveInstanceState(state); }
    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); return l; }
    private GradientDrawable box(int color, float radius, int stroke) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(radius)); g.setStroke(dp(1), stroke); return g; }
    private TextView text(String value, float size, int color, boolean strong) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color); t.setTypeface(strong ? bold : regular); t.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL); t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG); t.setLineSpacing(dp(2), 1.0f); return t;
    }
    private void buildHeader() {
        LinearLayout header = new LinearLayout(this); header.setOrientation(LinearLayout.HORIZONTAL); header.setGravity(Gravity.CENTER_VERTICAL); header.setPadding(dp(18), dp(12), dp(18), dp(8)); header.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        ImageView logo = new ImageView(this); logo.setImageResource(R.drawable.sales_logo); logo.setScaleType(ImageView.ScaleType.CENTER_CROP); logo.setBackground(box(surface, 15, edge)); logo.setClipToOutline(true); logo.setContentDescription("نشان مدیر فروش میلانو");
        header.addView(logo, new LinearLayout.LayoutParams(dp(58), dp(58)));
        LinearLayout title = column(); title.setPadding(dp(12), 0, dp(12), 0); title.addView(text("میلانو | مدیر فروش", 19, ink, true)); title.addView(text("نسخه مستقل • پیش‌نمایش", 11, muted, false));
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1)); root.addView(header, new LinearLayout.LayoutParams(-1, -2));
    }
    private void render() {
        page.removeAllViews();
        notice();
        if (current == 0) home(); else if (current == 1) orders(); else if (current == 2) visitors(); else if (current == 3) reports(); else more();
        buildDock(); scroll.post(() -> scroll.scrollTo(0, 0));
    }
    private LinearLayout card(String title, int icon, String subtitle) {
        LinearLayout c = column(); c.setPadding(dp(15), dp(14), dp(15), dp(15)); c.setBackground(box(surface, 22, edge));
        LinearLayout h = new LinearLayout(this); h.setOrientation(LinearLayout.HORIZONTAL); h.setGravity(Gravity.CENTER_VERTICAL); h.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        ImageView image = new ImageView(this); image.setImageResource(icon); image.setScaleType(ImageView.ScaleType.CENTER_CROP); image.setBackground(box(bg, 12, edge)); image.setClipToOutline(true); image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); h.addView(image, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout copy = column(); copy.setPadding(dp(10), 0, 0, 0); copy.addView(text(title, 16, ink, true)); if (subtitle != null && !subtitle.isEmpty()) copy.addView(text(subtitle, 10.5f, muted, false)); h.addView(copy, new LinearLayout.LayoutParams(0, -2, 1)); c.addView(h);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, dp(12)); page.addView(c, lp); return c;
    }
    private void line(LinearLayout c, String title, String detail) {
        TextView t = text(title + "\n" + detail, 12.5f, ink, false); t.setPadding(dp(12), dp(10), dp(12), dp(10)); t.setBackground(box(bg, 14, edge)); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, dp(9), 0, 0); c.addView(t, lp);
    }
    private void notice() {
        LinearLayout c = card("تنظیم سرور اختصاصی", R.drawable.tool_settings, "اتصال مستقیم SQL • نسخه آزمایشی");
        boolean configured = !SqlConnectionConfig.savedDatabase(this).isEmpty();
        line(c, configured ? "پروفایل سرور ذخیره شده است" : "سرور و پایگاه داده تنظیم نشده‌اند", "وضعیت فعلی ارتباط به‌صورت زنده بررسی نشده است. ورود مدیر، گزارش و تأیید هنوز فعال نیستند.");
        TextView action = text(configured ? "بازبینی تنظیمات سرور" : "تنظیم IP و انتخاب پایگاه داده", 13, Color.WHITE, true);
        action.setGravity(Gravity.CENTER); action.setPadding(dp(12), dp(10), dp(12), dp(10)); action.setMinimumHeight(dp(48));
        action.setBackground(box(Color.parseColor("#087351"), 14, edge)); action.setClickable(true); action.setFocusable(true);
        action.setOnClickListener(v -> SqlConnectionSetupDialog.show(this, !dark, regular, this::render));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, dp(10), 0, 0); c.addView(action, lp);
    }
    private void home() {
        LinearLayout c = card("میز کار مدیر فروش", R.drawable.tool_reports, "نمای کلی فعالیت ویزیتورها");
        line(c, "سفارش‌های نیازمند بررسی", "پس از اتصال امن و تأیید مجوزها نمایش داده می‌شود.");
        line(c, "عملکرد ویزیتورها", "گزارش و مقایسه بر اساس اطلاعات واقعی سرور خواهد بود.");
        line(c, "مبلغ پیش‌فاکتورها", "در این پیش‌نمایش عدد یا جمع ساختگی نمایش داده نمی‌شود.");
        LinearLayout alert = card("هشدارها و اولویت‌ها", R.drawable.sales_alert, "پیگیری پیش‌فاکتورها و مشتریان");
        line(alert, "هشدارهای قابل تنظیم", "پس از تکمیل مجوز مدیر فروش و منبع داده فعال خواهد شد.");
    }
    private void orders() {
        LinearLayout c = card("پیش‌فاکتورهای ارسالی", R.drawable.tool_invoice, "بازبینی و تفکیک بر اساس ویزیتور");
        line(c, "فهرست و جزئیات", "پس از اتصال، اقلام، مبالغ و وضعیت از سرور خوانده می‌شوند.");
        line(c, "تأیید مدیر", "در این پیش‌نمایش غیرفعال است؛ ثبت فاکتور رسمی در خود آتیران انجام می‌شود.");
        line(c, "جمع و فیلتر", "فیلتر و جمع دقیق پس از اتصال به داده معتبر فعال خواهد شد.");
    }
    private void visitors() {
        LinearLayout c = card("ویزیتورها", R.drawable.tool_customer, "نمایش و پیگیری عملکرد تیم فروش");
        line(c, "کارنامه هر ویزیتور", "داده‌ای برای نمایش در پیش‌نمایش وجود ندارد.");
        line(c, "محدوده دسترسی", "نسخه عملیاتی برای حساب مجاز مدیر فروش طراحی خواهد شد.");
        LinearLayout goal = card("اهداف و عملکرد", R.drawable.sales_goal, "مقایسه نتیجه با هدف معتبر");
        line(goal, "کارنامه ویزیتور", "نمایش هدف، بازدید و عملکرد با اطلاعات تأییدشده سرور در نسخه بعدی.");
        LinearLayout route = card("برنامه بازدید و مسیر", R.drawable.sales_route, "پیگیری میدانی با مجوز مربوط");
        line(route, "مسیر و بازدید", "جمع‌آوری موقعیت یا ردیابی در پیش‌نمایش انجام نمی‌شود.");
    }
    private void reports() {
        LinearLayout c = card("گزارش‌های فروش", R.drawable.tool_reports, "گزارش پیش‌فاکتور و عملکرد ویزیتورها");
        line(c, "گزارش بازه‌ای", "بدون اتصال به سرور در دسترس نیست.");
        line(c, "خروجی و اشتراک", "پیش از ارائه، به بررسی محتوا و مجوزها نیاز دارد.");
        LinearLayout goods = card("تحلیل کالا و فرصت", R.drawable.sales_product, "کالاهای پرفروش و مشتریان قابل پیگیری");
        line(goods, "پیشنهاد فروش", "پس از تأیید داده و منبع گزارش فعال خواهد شد.");
    }
    private void more() {
        LinearLayout customers = card("مشتریان و فرصت‌ها", R.drawable.tool_customer, "آخرین خرید و پیگیری مشتری");
        line(customers, "دسته‌بندی و یادآوری", "نیازمند اتصال گزارش‌ها و مجوز سروری مدیر فروش است.");
        LinearLayout team = card("همکاری با ویزیتورها", R.drawable.sales_team, "یادداشت و درخواست اصلاح");
        line(team, "پیام و سابقه تصمیم", "در نسخه آزمایشی پیام یا تصمیمی ثبت نمی‌شود.");
        LinearLayout security = card("دسترسی و امنیت", R.drawable.tool_settings, "حساب مجاز مدیر فروش");
        line(security, "کنترل سمت سرور", "ورود و اختیار تأیید هنوز پیاده‌سازی نشده است. تنظیم SQL به‌تنهایی به معنی احراز هویت مدیر فروش نیست.");
    }
    private void buildDock() {
        dock.removeAllViews();
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            LinearLayout item = column(); item.setGravity(Gravity.CENTER); item.setPadding(dp(2), dp(4), dp(2), dp(4)); item.setMinimumHeight(dp(64));
            if (i == current) item.setBackground(box(bg, 16, accent));
            ImageView iv = new ImageView(this); iv.setImageResource(icons[i]); iv.setScaleType(ImageView.ScaleType.CENTER_CROP); iv.setBackground(box(bg, 9, edge)); iv.setClipToOutline(true); iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); item.addView(iv, new LinearLayout.LayoutParams(dp(34), dp(34)));
            TextView label = text(labels[i], 9.5f, i == current ? accent : muted, i == current); label.setGravity(Gravity.CENTER); item.addView(label, new LinearLayout.LayoutParams(-1, -2));
            item.setClickable(true); item.setFocusable(true); item.setContentDescription(labels[i] + (i == current ? "، صفحه فعلی" : "")); item.setOnClickListener(v -> { current = index; render(); }); dock.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }
}
