package ir.meelano.salesmanager;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import java.util.Locale;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Preview; decision writes are experimental, debug-only and require separate server opt-in. */
public final class MainActivity extends Activity {
    static final String PREFS_NAME = "sales_manager_connection";
    private static final int CREATE_SUMMARY_CSV = 4101;
    private static final int CREATE_REVIEW_CSV = 4102;
    private byte[] pendingExportCsv;
    private boolean exportInProgress;
    private boolean decisionActionInProgress;
    private boolean dark;
    private int bg, surface, ink, muted, edge, accent, gold;
    private Typeface regular, bold;
    private LinearLayout root, page, dock;
    private ScrollView scroll;
    private int current;
    private int renderGeneration;
    private final ExecutorService dataWorker = Executors.newSingleThreadExecutor();
    private String targetSection;
    private View targetView;
    private static final class Destination {
        final String title, detail, keywords, section; final int icon, page;
        Destination(String title, String detail, String keywords, String section, int icon, int page) {
            this.title = title; this.detail = detail; this.keywords = keywords; this.section = section; this.icon = icon; this.page = page;
        }
    }
    private final Destination[] destinations = {
        new Destination("پیش‌فاکتورها", "بازبینی، تأیید و اصلاح", "سفارش فاکتور رد", "پیش‌فاکتورهای ارسالی", R.drawable.luxe_orders, 1),
        new Destination("هشدارها و اولویت‌ها", "موارد نیازمند پیگیری", "اعلان یادآوری", "هشدارها و اولویت‌ها", R.drawable.sales_alert, 0),
        new Destination("ویزیتورها", "اعضای تیم و کارنامه", "پرسنل عملکرد", "ویزیتورها", R.drawable.luxe_customers, 2),
        new Destination("اهداف و عملکرد", "هدف‌گذاری و مقایسه", "کارنامه هدف فروش", "اهداف و عملکرد", R.drawable.sales_goal, 2),
        new Destination("بازدید و مسیر", "برنامه و فعالیت میدانی", "نقشه مسیر مکان", "برنامه بازدید و مسیر", R.drawable.sales_route, 2),
        new Destination("گزارش‌های فروش", "تحلیل و خروجی", "گزارش ساز اکسل", "گزارش‌های فروش", R.drawable.luxe_insights, 3),
        new Destination("تحلیل کالا", "کالا و فرصت‌های فروش", "محصول پرفروش", "تحلیل کالا و فرصت", R.drawable.sales_product, 3),
        new Destination("مشتریان و فرصت‌ها", "پیگیری ارتباط با مشتری", "مشتری خرید", "مشتریان و فرصت‌ها", R.drawable.tool_customer, 4),
        new Destination("همکاری با ویزیتورها", "ارتباط و درخواست اصلاح", "پیام تیم", "همکاری با ویزیتورها", R.drawable.sales_team, 4),
        new Destination("اتصال و امنیت", "تنظیم سرور و دسترسی", "تنظیمات دیتابیس شبکه sql ip امنیت", "تنظیم سرور اختصاصی", R.drawable.tool_settings, 4)
    };
    private final String[] labels = {"خانه", "پیش‌فاکتورها", "ویزیتورها", "گزارش‌ها", "بیشتر"};
    private final int[] icons = {R.drawable.sales_logo, R.drawable.luxe_orders, R.drawable.luxe_customers, R.drawable.luxe_insights, R.drawable.tool_settings};

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        bg = Color.parseColor(dark ? "#071A16" : "#F4F3EE");
        surface = Color.parseColor(dark ? "#102B24" : "#FFFFFF");
        ink = Color.parseColor(dark ? "#F0F8F3" : "#102E24");
        muted = Color.parseColor(dark ? "#B4CFC1" : "#4B6C5C");
        edge = Color.parseColor(dark ? "#315749" : "#E2E8DE");
        accent = Color.parseColor(dark ? "#78D3A9" : "#116148");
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

    @Override protected void onDestroy() { renderGeneration++; dataWorker.shutdownNow(); super.onDestroy(); }
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != CREATE_SUMMARY_CSV && requestCode != CREATE_REVIEW_CSV) return;
        byte[] content = pendingExportCsv; pendingExportCsv = null; exportInProgress = false;
        if (resultCode != RESULT_OK) return;
        Uri uri = data == null ? null : data.getData();
        if (content == null || uri == null) {
            Toast.makeText(this, "خروجی در دسترس نیست؛ گزارش را دوباره دریافت کنید.", Toast.LENGTH_LONG).show(); return;
        }
        android.content.Context app = getApplicationContext();
        dataWorker.execute(() -> {
            boolean success = false;
            try (OutputStream out = app.getContentResolver().openOutputStream(uri, "w")) {
                if (out == null) throw new java.io.IOException("Unable to open output");
                out.write(content); out.flush(); success = true;
            } catch (Exception ignored) { success = false; }
            final boolean written = success;
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) Toast.makeText(this,
                        written ? "فایل خروجی ذخیره شد." : "ذخیره کامل نشد؛ ممکن است فایل ناقص ایجاد شده باشد.", Toast.LENGTH_LONG).show();
            });
        });
    }
    private void exportSummary(ManagerSummaryRepository.Summary summary) {
        if (exportInProgress) { Toast.makeText(this, "یک خروجی دیگر در حال انجام است.", Toast.LENGTH_SHORT).show(); return; }
        exportInProgress = true;
        try {
            pendingExportCsv = SummaryCsv.encode(summary);
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("text/csv");
            intent.putExtra(Intent.EXTRA_TITLE, "meelano-prefactor-summary.csv");
            startActivityForResult(intent, CREATE_SUMMARY_CSV);
        } catch (Exception ignored) {
            pendingExportCsv = null; exportInProgress = false;
            Toast.makeText(this, "باز کردن محل ذخیره خروجی ممکن نشد.", Toast.LENGTH_LONG).show();
        }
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
        renderGeneration++;
        page.removeAllViews(); targetView = null;
        if (current == 0) home(); else if (current == 1) orders(); else if (current == 2) visitors(); else if (current == 3) reports(); else { more(); notice(); }
        buildDock();
        View destination = targetView; targetSection = null;
        scroll.post(() -> { if (destination != null) scroll.smoothScrollTo(0, destination.getTop()); else scroll.scrollTo(0, 0); });
    }
    private LinearLayout card(String title, int icon, String subtitle) {
        LinearLayout c = column(); c.setPadding(dp(15), dp(14), dp(15), dp(15)); c.setBackground(box(surface, 22, edge));
        LinearLayout h = new LinearLayout(this); h.setOrientation(LinearLayout.HORIZONTAL); h.setGravity(Gravity.CENTER_VERTICAL); h.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        ImageView image = new ImageView(this); image.setImageResource(icon); image.setScaleType(ImageView.ScaleType.CENTER_CROP); image.setBackground(box(bg, 12, edge)); image.setClipToOutline(true); image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); h.addView(image, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout copy = column(); copy.setPadding(dp(10), 0, 0, 0); copy.addView(text(title, 16, ink, true)); if (subtitle != null && !subtitle.isEmpty()) copy.addView(text(subtitle, 10.5f, muted, false)); h.addView(copy, new LinearLayout.LayoutParams(0, -2, 1)); c.addView(h);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, dp(12)); page.addView(c, lp); if (title.equals(targetSection)) targetView = c; return c;
    }
    private void line(LinearLayout c, String title, String detail) {
        TextView t = text(title + "\n" + detail, 12.5f, ink, false); t.setPadding(dp(12), dp(10), dp(12), dp(10)); t.setBackground(box(bg, 14, edge)); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, dp(9), 0, 0); c.addView(t, lp);
    }
    private void notice() {
        LinearLayout c = card("تنظیم سرور اختصاصی", R.drawable.tool_settings, "اتصال مستقیم SQL • نسخه آزمایشی");
        boolean configured = !SqlConnectionConfig.savedDatabase(this).isEmpty();
        line(c, configured ? "پروفایل سرور ذخیره شده است" : "سرور و پایگاه داده تنظیم نشده‌اند", "وضعیت فعلی ارتباط به‌صورت زنده بررسی نشده است. ورود آتیران، گزارش و تأیید هنوز فعال نیستند؛ خواندن پیش‌فاکتور به نصب و مجوز سروری نیاز دارد.");
        TextView action = text(configured ? "بازبینی تنظیمات سرور" : "تنظیم IP و انتخاب پایگاه داده", 13, Color.WHITE, true);
        action.setGravity(Gravity.CENTER); action.setPadding(dp(12), dp(10), dp(12), dp(10)); action.setMinimumHeight(dp(48));
        action.setBackground(box(Color.parseColor("#116148"), 14, edge)); action.setClickable(true); action.setFocusable(true);
        action.setOnClickListener(v -> SqlConnectionSetupDialog.show(this, !dark, regular, this::render));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, dp(10), 0, 0); c.addView(action, lp);
        TextView accessStatus = text("مجوز سرور هنوز بررسی نشده است.", 11, muted, false);
        accessStatus.setPadding(dp(4), dp(10), dp(4), dp(4)); c.addView(accessStatus);
        TextView check = text("بررسی آزمایشی مجوز مدیر فروش", 13, accent, true);
        check.setGravity(Gravity.CENTER); check.setPadding(dp(12), dp(10), dp(12), dp(10)); check.setMinimumHeight(dp(48));
        check.setBackground(box(bg, 14, edge)); check.setClickable(true); check.setFocusable(true); c.addView(check);
        int generation = renderGeneration;
        check.setOnClickListener(v -> {
            check.setEnabled(false); accessStatus.setText("در حال بررسی مجوز آزمایشی سرور...");
            android.content.Context app = getApplicationContext();
            dataWorker.execute(() -> {
                final boolean[] profilePresent = {true}, connectionOpened = {false};
                try {
                    ManagerAccessCheck access = new ManagerAccessCheck(() -> {
                        SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                        if (profile == null) { profilePresent[0] = false; throw new IllegalStateException("SQL profile not configured"); }
                        java.sql.Connection connection = SqlConnectionConfig.connect(profile, null);
                        connectionOpened[0] = true;
                        return connection;
                    });
                    access.verify();
                    runOnUiThread(() -> { if (viewCurrent(generation, 4)) {
                        check.setEnabled(true); accessStatus.setText("مجوز قرارداد آزمایشی در این لحظه تأیید شد. این نتیجه ورود با رمز آتیران، امنیت ارتباط یا مجوز همه عملیات را ثابت نمی‌کند.");
                    } });
                } catch (Exception error) {
                    String diagnosis = AccessFailureDiagnostic.message(AccessFailureDiagnostic.classify(profilePresent[0], connectionOpened[0], error));
                    runOnUiThread(() -> { if (viewCurrent(generation, 4)) {
                        check.setEnabled(true); accessStatus.setText(diagnosis + "\nدسترسی تأیید نشده است. این تشخیص قطعی نیست؛ اطلاعات حساس یا رمز را ارسال نکنید.");
                    } });
                }
            });
        });
    }
    private void home() {
        LinearLayout hero = column(); hero.setPadding(dp(20), dp(20), dp(20), dp(20));
        GradientDrawable background = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Color.parseColor("#0B382B"), Color.parseColor("#10251F")});
        background.setCornerRadius(dp(25)); hero.setBackground(background);
        hero.addView(text("MILANO  /  SALES MANAGER", 10, Color.parseColor("#D6BE7A"), true));
        TextView headline = text("میز فرمان فروش", 23, Color.WHITE, true); headline.setPadding(0, dp(7), 0, dp(2)); hero.addView(headline);
        hero.addView(text("همه مسیرهای مدیریت فروش، در یک نگاه", 12, Color.parseColor("#C6DBD0"), false));
        TextView pill = text("نسخه پیش‌نمایش  •  اتصال و داده‌ها نیازمند بررسی هستند", 10.5f, Color.parseColor("#EDDAAA"), true);
        pill.setPadding(dp(10), dp(8), dp(10), dp(8)); pill.setBackground(box(Color.parseColor("#21473A"), 12, Color.parseColor("#51725B")));
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(-1, -2); pillLp.setMargins(0, dp(14), 0, 0); hero.addView(pill, pillLp);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(-1, -2); heroLp.setMargins(0, 0, 0, dp(17)); page.addView(hero, heroLp);
        heading("دسترسی سریع", "پرکاربردترین مسیرهای مدیریت");
        LinearLayout quick = new LinearLayout(this); quick.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); quick.setOrientation(LinearLayout.HORIZONTAL);
        quickTile(quick, destinations[0]); quickTile(quick, destinations[2]); quickTile(quick, destinations[5]);
        LinearLayout.LayoutParams quickLp = new LinearLayout.LayoutParams(-1, -2); quickLp.setMargins(0, 0, 0, dp(20)); page.addView(quick, quickLp);
        heading("همه بخش‌ها", "نام بخش یا موضوع موردنظر را جست‌وجو کنید");
        EditText search = new EditText(this); search.setSingleLine(true); search.setTextSize(13); search.setTypeface(regular); search.setTextColor(ink); search.setHintTextColor(muted);
        search.setHint("جست‌وجو؛ مثلاً مشتری، هدف، گزارش..."); search.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG); search.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        search.setPadding(dp(14), dp(8), dp(14), dp(8)); search.setMinHeight(dp(50)); search.setBackground(box(surface, 15, edge));
        page.addView(search, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout results = column(); LinearLayout.LayoutParams resLp = new LinearLayout.LayoutParams(-1, -2); resLp.setMargins(0, dp(12), 0, dp(10)); page.addView(results, resLp);
        Runnable update = () -> fillDirectory(results, search.getText().toString());
        search.addTextChangedListener(new TextWatcher() { public void beforeTextChanged(CharSequence s, int st, int count, int after) {} public void onTextChanged(CharSequence s, int st, int before, int count) { update.run(); } public void afterTextChanged(Editable e) {} });
        update.run();
        LinearLayout alert = card("هشدارها و اولویت‌ها", R.drawable.sales_alert, "پیگیری پیش‌فاکتورها و مشتریان");
        line(alert, "پیگیری وضعیت پیش‌فاکتورها", "شمارش خواندنی همه رکوردها، بدون فیلتر تاریخ؛ دریافت فقط پس از نصب قرارداد و تأیید مجوز سرور امکان‌پذیر است. اعلان خودکار فعال نیست.");
        TextView alertStatus = text("هنوز آماری دریافت نشده است.", 11, muted, false); alertStatus.setPadding(dp(4), dp(10), dp(4), dp(4)); alert.addView(alertStatus);
        TextView loadAlerts = text("دریافت شمارش موارد نیازمند پیگیری", 13, Color.WHITE, true); loadAlerts.setGravity(Gravity.CENTER); loadAlerts.setPadding(dp(12), dp(10), dp(12), dp(10)); loadAlerts.setMinimumHeight(dp(48));
        loadAlerts.setBackground(box(Color.parseColor("#116148"), 14, edge)); loadAlerts.setClickable(true); loadAlerts.setFocusable(true);
        LinearLayout.LayoutParams alertLp = new LinearLayout.LayoutParams(-1, -2); alertLp.setMargins(0, dp(8), 0, dp(8)); alert.addView(loadAlerts, alertLp);
        LinearLayout alertResults = column(); alert.addView(alertResults); int generation = renderGeneration;
        loadAlerts.setOnClickListener(v -> {
            alertResults.removeAllViews(); loadAlerts.setEnabled(false); alertStatus.setText("در حال بررسی مجوز و دریافت شمارش...");
            android.content.Context app = getApplicationContext();
            dataWorker.execute(() -> {
                try {
                    ManagerAlertsRepository repo = new ManagerAlertsRepository(() -> {
                        SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                        if (profile == null) throw new IllegalStateException("SQL profile not configured");
                        return SqlConnectionConfig.connect(profile, null);
                    });
                    ManagerAlertsRepository.Counts counts = repo.read();
                    runOnUiThread(() -> {
                        if (!viewCurrent(generation, 0)) return;
                        loadAlerts.setEnabled(true); alertStatus.setText("وضعیت هنگام دریافت • بدون به‌روزرسانی خودکار");
                        line(alertResults, "منتظر بررسی", Long.toString(counts.pending) + " پیش‌فاکتور با وضعیت pending_approval");
                        line(alertResults, "نیازمند اصلاح", Long.toString(counts.revision) + " پیش‌فاکتور با وضعیت needs_revision");
                        line(alertResults, "محدوده شمارش", "از " + counts.total + " رکورد با تمام وضعیت‌ها؛ این اعداد مهلت، اعلان یا فروش قطعی نیستند.");
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> { if (viewCurrent(generation, 0)) { loadAlerts.setEnabled(true); alertStatus.setText("دریافت انجام نشد؛ اتصال، نصب قرارداد و مجوز سرور را بررسی کنید."); } });
                }
            });
        });
    }
    private void heading(String title, String subtitle) {
        TextView h = text(title, 16, ink, true); page.addView(h);
        TextView sub = text(subtitle, 11, muted, false); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, dp(2), 0, dp(10)); page.addView(sub, lp);
    }
    private void go(Destination d) { current = d.page; targetSection = d.section; render(); }
    private void quickTile(LinearLayout row, Destination d) {
        LinearLayout tile = column(); tile.setGravity(Gravity.CENTER); tile.setPadding(dp(3), dp(12), dp(3), dp(10)); tile.setMinimumHeight(dp(104)); tile.setBackground(box(surface, 18, edge));
        ImageView icon = new ImageView(this); icon.setImageResource(d.icon); icon.setScaleType(ImageView.ScaleType.CENTER_CROP); icon.setClipToOutline(true); icon.setBackground(box(bg, 12, edge)); icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); tile.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView label = text(d.title, 10.5f, ink, true); label.setGravity(Gravity.CENTER); label.setPadding(0, dp(6), 0, 0); tile.addView(label);
        tile.setClickable(true); tile.setFocusable(true); tile.setContentDescription("رفتن به " + d.title); tile.setOnClickListener(v -> go(d));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1); lp.setMargins(dp(3), 0, dp(3), 0); row.addView(tile, lp);
    }
    private String normalize(String input) { return input.trim().toLowerCase(Locale.ROOT).replace('ي', 'ی').replace('ك', 'ک').replace("‌", " "); }
    private void fillDirectory(LinearLayout results, String query) {
        results.removeAllViews(); String q = normalize(query); int count = 0; int group = -1;
        String[] groups = {"عملیات روزانه", "تیم و فعالیت میدانی", "تحلیل و گزارش", "ارتباط و تنظیمات"};
        for (int i = 0; i < destinations.length; i++) {
            Destination d = destinations[i];
            if (!q.isEmpty() && !normalize(d.title + " " + d.detail + " " + d.keywords).contains(q)) continue;
            int nextGroup = i < 2 ? 0 : i < 5 ? 1 : i < 7 ? 2 : 3;
            if (group != nextGroup) { group = nextGroup; TextView title = text(groups[group], 11, gold, true); title.setPadding(dp(3), dp(12), 0, dp(6)); results.addView(title); }
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL); row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); row.setPadding(dp(11), dp(9), dp(11), dp(9)); row.setMinimumHeight(dp(68)); row.setBackground(box(surface, 16, edge));
            ImageView image = new ImageView(this); image.setImageResource(d.icon); image.setScaleType(ImageView.ScaleType.CENTER_CROP); image.setClipToOutline(true); image.setBackground(box(bg, 10, edge)); image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); row.addView(image, new LinearLayout.LayoutParams(dp(44), dp(44)));
            LinearLayout copy = column(); copy.setPadding(dp(10), 0, dp(10), 0); copy.addView(text(d.title, 13, ink, true)); copy.addView(text(d.detail, 10.5f, muted, false)); row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            TextView arrow = text("‹", 24, gold, true); arrow.setGravity(Gravity.CENTER); row.addView(arrow, new LinearLayout.LayoutParams(dp(24), -2));
            row.setClickable(true); row.setFocusable(true); row.setContentDescription("رفتن به " + d.title + "، " + d.detail); row.setOnClickListener(v -> go(d));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, dp(7)); results.addView(row, lp); count++;
        }
        if (count == 0) { TextView empty = text("بخشی پیدا نشد؛ عبارت دیگری را امتحان کنید.", 12, muted, false); empty.setPadding(dp(8), dp(18), dp(8), dp(18)); results.addView(empty); }
    }
    private void orders() {
        LinearLayout c = card("پیش‌فاکتورهای ارسالی", R.drawable.luxe_orders, "خواندن مشروط به مجوز سمت سرور");
        line(c, "دسترسی امن", "برای دریافت، قرارداد آزمایشی مدیر فروش باید توسط مسئول سرور نصب و به حساب SQL اختصاصی مجوز داده شود. هر صفحه حداکثر ۲۰۰ مورد دارد. صفحه‌های بعدی تصویر ثابت از کل داده‌ها نیستند و تغییرات هم‌زمان ممکن است بر نتیجه اثر بگذارند.");
        line(c, "تصمیم پیش‌فاکتور", "ثبت تصمیم فقط در نسخه دیباگ و محیط آزمایشی با فعال‌سازی صریح مسئول سرور در دست توسعه است؛ روی دیتابیس عملیاتی استفاده نکنید. فاکتور رسمی همچنان دستی در آتیران ثبت می‌شود.");
        TextView status = text("دریافت داده هنوز انجام نشده است.", 11, muted, false);
        status.setPadding(dp(4), dp(10), dp(4), dp(4)); c.addView(status);
        TextView load = text("دریافت فهرست پیش‌فاکتورها", 13, Color.WHITE, true);
        load.setGravity(Gravity.CENTER); load.setPadding(dp(12), dp(10), dp(12), dp(10)); load.setMinimumHeight(dp(48));
        load.setBackground(box(Color.parseColor("#116148"), 14, edge)); load.setClickable(true); load.setFocusable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, dp(8), 0, dp(8)); c.addView(load, lp);
        TextView older = text("دریافت موارد قدیمی‌تر", 13, accent, true);
        older.setGravity(Gravity.CENTER); older.setPadding(dp(12), dp(10), dp(12), dp(10)); older.setMinimumHeight(dp(48));
        older.setBackground(box(bg, 14, edge)); older.setClickable(true); older.setFocusable(true); older.setEnabled(false); c.addView(older);
        EditText idInput = new EditText(this);
        idInput.setSingleLine(true); idInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        idInput.setHint("شماره پیش‌فاکتور"); idInput.setContentDescription("شماره پیش‌فاکتور برای جست‌وجو");
        idInput.setTextColor(ink); idInput.setHintTextColor(muted); idInput.setTypeface(regular); c.addView(idInput);
        TextView search = text("جست‌وجو با شماره", 13, accent, true);
        search.setGravity(Gravity.CENTER); search.setPadding(dp(12), dp(10), dp(12), dp(10)); search.setMinimumHeight(dp(48));
        search.setBackground(box(bg, 14, edge)); search.setClickable(true); search.setFocusable(true); c.addView(search);
        if (isDebugPreview()) {
            TextView recovery = text("بررسی درخواست تصمیم آزمایشی حل‌نشده", 12, accent, true);
            recovery.setGravity(Gravity.CENTER); recovery.setPadding(dp(12), dp(10), dp(12), dp(10)); recovery.setMinimumHeight(dp(48));
            recovery.setBackground(box(bg, 14, edge)); recovery.setClickable(true); recovery.setFocusable(true); c.addView(recovery);
            int token = renderGeneration;
            recovery.setOnClickListener(v -> showDecisionRecovery(token));
        }
        LinearLayout results = column(); c.addView(results);
        int generation = renderGeneration;
        final long[] cursor = {0};
        final boolean[] mayHaveOlder = {false};
        java.util.function.Consumer<Boolean> fetch = before -> {
            long requestedCursor = before ? cursor[0] : 0;
            load.setEnabled(false); older.setEnabled(false); search.setEnabled(false); idInput.setEnabled(false);
            status.setText("در حال بررسی مجوز و دریافت صفحه...");
            dataWorker.execute(() -> {
                try {
                    List<ManagerPrefactorsRepository.Prefactor> rows = before
                            ? prefactors().listBefore(requestedCursor) : prefactors().list();
                    runOnUiThread(() -> {
                        if (!viewCurrent(generation)) return;
                        load.setEnabled(true); search.setEnabled(true); idInput.setEnabled(true);
                        if (rows.isEmpty() && before) {
                            mayHaveOlder[0] = false; older.setEnabled(false);
                            status.setText("مورد قدیمی‌تری یافت نشد؛ صفحه قبلی همچنان نمایش داده می‌شود."); return;
                        }
                        results.removeAllViews();
                        mayHaveOlder[0] = rows.size() == ManagerPrefactorsRepository.SERVER_LIMIT;
                        older.setEnabled(mayHaveOlder[0]);
                        cursor[0] = rows.isEmpty() ? 0 : rows.get(rows.size() - 1).id;
                        status.setText(rows.isEmpty() ? "پیش‌فاکتوری یافت نشد."
                                : "تعداد این صفحه: " + rows.size() + " • " + (mayHaveOlder[0] ? "ممکن است موارد قدیمی‌تری وجود داشته باشد." : "پایان فهرست در زمان دریافت این صفحه."));
                        for (ManagerPrefactorsRepository.Prefactor row : rows) prefactorRow(results, row, generation);
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> {
                        if (!viewCurrent(generation)) return;
                        load.setEnabled(true); search.setEnabled(true); idInput.setEnabled(true); older.setEnabled(mayHaveOlder[0]);
                        status.setText("دریافت صفحه انجام نشد؛ اتصال، نصب رویه و مجوز سرور را بررسی کنید. صفحه قبلی تغییر نکرده است.");
                    });
                }
            });
        };
        load.setOnClickListener(v -> fetch.accept(false));
        older.setOnClickListener(v -> { if (mayHaveOlder[0] && cursor[0] > 0) fetch.accept(true); });
        search.setOnClickListener(v -> {
            final long id;
            try { id = PrefactorIdInput.parse(idInput.getText().toString()); }
            catch (IllegalArgumentException invalid) { status.setText("شماره معتبر و مثبت پیش‌فاکتور را وارد کنید."); return; }
            search.setEnabled(false); idInput.setEnabled(false); load.setEnabled(false); older.setEnabled(false);
            status.setText("در حال جست‌وجو و بررسی مجوز...");
            dataWorker.execute(() -> {
                try {
                    ManagerPrefactorsRepository.Prefactor found = prefactors().findById(id);
                    runOnUiThread(() -> {
                        if (!viewCurrent(generation)) return;
                        search.setEnabled(true); idInput.setEnabled(true); load.setEnabled(true);
                        older.setEnabled(false); mayHaveOlder[0] = false; cursor[0] = 0; results.removeAllViews();
                        status.setText(found == null ? "پیش‌فاکتوری با این شماره یافت نشد." : "یک پیش‌فاکتور یافت شد.");
                        if (found != null) prefactorRow(results, found, generation);
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> {
                        if (!viewCurrent(generation)) return;
                        search.setEnabled(true); idInput.setEnabled(true); load.setEnabled(true); older.setEnabled(mayHaveOlder[0]);
                        status.setText("جست‌وجو انجام نشد؛ اتصال، رویه آزمایشی و مجوز سرور را بررسی کنید. نتیجه قبلی تغییر نکرده است.");
                    });
                }
            });
        });
    }

    private boolean viewCurrent(int generation) { return viewCurrent(generation, 1); }
    private boolean viewCurrent(int generation, int expectedPage) { return !isFinishing() && !isDestroyed() && current == expectedPage && renderGeneration == generation; }
    private ManagerPrefactorsRepository prefactors() {
        android.content.Context app = getApplicationContext();
        return new ManagerPrefactorsRepository(() -> {
            SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
            if (profile == null) throw new IllegalStateException("SQL profile not configured");
            return SqlConnectionConfig.connect(profile, null);
        });
    }
    private String display(String value) { return value == null || value.trim().isEmpty() ? "—" : value; }
    private String amount(BigDecimal value) { return value == null ? "نامشخص" : value.toPlainString(); }
    private void prefactorRow(LinearLayout results, ManagerPrefactorsRepository.Prefactor row, int generation) {
        TextView item = text("شماره " + row.id + "  •  " + display(row.customerName) + "\nویزیتور: " + display(row.visitorName)
                + "  |  مبلغ: " + amount(row.total) + "\nوضعیت: " + display(row.status) + "  •  " + display(row.createdAt) + "\nمشاهده اقلام  ‹", 12, ink, false);
        item.setPadding(dp(12), dp(11), dp(12), dp(11)); item.setMinimumHeight(dp(52)); item.setBackground(box(bg, 14, edge));
        item.setClickable(true); item.setFocusable(true); item.setOnClickListener(v -> showPrefactorItems(row, generation));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, dp(8), 0, 0); results.addView(item, lp);
    }
    private void showPrefactorItems(ManagerPrefactorsRepository.Prefactor row, int generation) {
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("اقلام پیش‌فاکتور " + row.id)
                .setMessage("در حال دریافت اقلام...").setPositiveButton("بستن", null)
                .setNegativeButton("خروجی CSV آزمایشی", (d, which) -> {
                    if (viewCurrent(generation)) confirmReviewExport(row.id, generation);
                })
                .setNeutralButton("مرور کامل آزمایشی", (d, which) -> {
                    if (viewCurrent(generation)) showCompleteReview(row.id, generation);
                }).create();
        dialog.show();
        dataWorker.execute(() -> {
            try {
                List<ManagerPrefactorsRepository.Item> items = prefactors().items(row.id);
                StringBuilder detail = new StringBuilder();
                for (ManagerPrefactorsRepository.Item item : items) {
                    if (detail.length() > 0) detail.append("\n\n");
                    detail.append(display(item.name)).append("\nتعداد: ").append(amount(item.quantity)).append(" ").append(display(item.unit))
                            .append("  •  قیمت: ").append(amount(item.price)).append("\nمبلغ: ").append(amount(item.amount));
                }
                if (items.isEmpty()) detail.append("قلمی یافت نشد.");
                String message = detail.toString();
                runOnUiThread(() -> { if (viewCurrent(generation) && dialog.isShowing()) dialog.setMessage(message); });
            } catch (Exception error) {
                runOnUiThread(() -> { if (viewCurrent(generation) && dialog.isShowing()) dialog.setMessage("دریافت اقلام انجام نشد؛ اتصال و مجوز سرور را بررسی کنید."); });
            }
        });
    }
    private void confirmReviewExport(long id, int generation) {
        new AlertDialog.Builder(this).setTitle("خروجی کامل آزمایشی")
                .setMessage("فایل شامل همه ستون‌های خام سربرگ و اقلام است و ممکن است اطلاعات شخصی یا محرمانه داشته باشد. این فایل فاکتور رسمی نیست. برای کاهش خطر فرمول، ابتدای متن‌های دیتابیس علامت تک‌نقل‌قول اضافه می‌شود؛ رفتار همه برنامه‌های صفحه‌گسترده تضمین نمی‌شود. فقط در محل امن ذخیره کنید.")
                .setNegativeButton("انصراف", null).setPositiveButton("دریافت و انتخاب محل", (d, which) -> {
                    if (!viewCurrent(generation)) return;
                    if (exportInProgress) { Toast.makeText(this, "یک خروجی دیگر در حال انجام است.", Toast.LENGTH_SHORT).show(); return; }
                    exportInProgress = true;
                    Toast.makeText(this, "در حال دریافت تصویر کامل برای خروجی...", Toast.LENGTH_SHORT).show();
                    android.content.Context app = getApplicationContext();
                    dataWorker.execute(() -> {
                        try {
                            ManagerDecisionRepository repo = new ManagerDecisionRepository(() -> {
                                SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                                if (profile == null) throw new IllegalStateException("SQL profile not configured");
                                return SqlConnectionConfig.connect(profile, null);
                            });
                            byte[] csv = ReviewCsv.encode(id, DecisionSnapshotParser.parse(repo.review(id)));
                            runOnUiThread(() -> {
                                if (!viewCurrent(generation)) { exportInProgress = false; return; }
                                try {
                                    pendingExportCsv = csv;
                                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                                    intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("text/csv");
                                    intent.putExtra(Intent.EXTRA_TITLE, "meelano-prefactor-" + id + "-review.csv");
                                    startActivityForResult(intent, CREATE_REVIEW_CSV);
                                } catch (Exception ignored) {
                                    pendingExportCsv = null; exportInProgress = false;
                                    Toast.makeText(this, "باز کردن محل ذخیره خروجی ممکن نشد.", Toast.LENGTH_LONG).show();
                                }
                            });
                        } catch (Exception ignored) {
                            runOnUiThread(() -> { exportInProgress = false; if (viewCurrent(generation)) Toast.makeText(this,
                                    "خروجی کامل آماده نشد؛ اتصال، مجوز، اندازه و قرارداد آزمایشی را بررسی کنید.", Toast.LENGTH_LONG).show(); });
                        }
                    });
                }).show();
    }
    private boolean isDebugPreview() {
        return (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
    }
    private static boolean sameSqlProfile(SqlConnectionConfig.Profile a, SqlConnectionConfig.Profile b) {
        return a != null && b != null && a.port == b.port && a.host.equals(b.host) && a.database.equals(b.database)
                && a.user.equals(b.user) && a.password.equals(b.password);
    }
    /** Experimental review; the decision path exists only in debuggable builds. */
    private void showCompleteReview(long id, int generation) {
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("مرور آزمایشی پیش‌فاکتور " + id)
                .setMessage("در حال دریافت تصویر کامل...")
                .setPositiveButton("بستن", null).setNegativeButton("قبلی", null).setNeutralButton("بعدی", null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);
        android.content.Context app = getApplicationContext();
        dataWorker.execute(() -> {
            try {
                SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                if (profile == null) throw new IllegalStateException("SQL profile not configured");
                ManagerDecisionRepository repo = new ManagerDecisionRepository(() -> SqlConnectionConfig.connect(profile, null));
                ManagerDecisionRepository.Review review = repo.review(id);
                DecisionSnapshotParser.Snapshot snapshot = DecisionSnapshotParser.parse(review);
                runOnUiThread(() -> {
                    if (!viewCurrent(generation) || !dialog.isShowing()) return;
                    final int[] pageIndex = {0};
                    final boolean[] visited = new boolean[snapshot.items.size() + 1];
                    Runnable update = () -> {
                        int index = pageIndex[0]; visited[index] = true;
                        List<DecisionSnapshotParser.Field> fields = index == 0 ? snapshot.header : snapshot.items.get(index - 1);
                        StringBuilder message = new StringBuilder("تمام فیلدها را بررسی کنید؛ تصمیم فقط برای محیط آزمایشی است.\n");
                        message.append(index == 0 ? "سربرگ" : "قلم " + index + " از " + snapshot.items.size());
                        if (index == 0 && snapshot.items.isEmpty()) message.append(" • بدون قلم");
                        for (DecisionSnapshotParser.Field field : fields) {
                            message.append("\n\n").append(field.name).append(":\n");
                            message.append(field.isNull ? "(مقدار NULL)" : field.value.isEmpty() ? "(متن خالی)" : field.value);
                        }
                        dialog.setMessage(message.toString());
                        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(index > 0);
                        boolean last = index == snapshot.items.size();
                        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setText(last ? "تصمیم آزمایشی" : "بعدی");
                        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(!last || DecisionUiPolicy.canStart(isDebugPreview(), visited));
                    };
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> { if (pageIndex[0] > 0) { pageIndex[0]--; update.run(); } });
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                        if (pageIndex[0] < snapshot.items.size()) { pageIndex[0]++; update.run(); return; }
                        if (!DecisionUiPolicy.canStart(isDebugPreview(), visited)) return;
                        dialog.dismiss(); confirmExperimentalDecision(review, profile, generation);
                    });
                    update.run();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (viewCurrent(generation) && dialog.isShowing()) dialog.setMessage("مرور کامل دریافت نشد. این قابلیت به قرارداد و مجوز جداگانه در محیط آزمایشی نیاز دارد؛ هیچ تصمیمی ثبت نشده است.");
                });
            }
        });
    }
    private void confirmExperimentalDecision(ManagerDecisionRepository.Review review, SqlConnectionConfig.Profile reviewedProfile, int generation) {
        if (!isDebugPreview() || !viewCurrent(generation)) return;
        new AlertDialog.Builder(this).setTitle("تأیید بررسی کامل")
                .setMessage("آیا تمام ستون‌های سربرگ و همه اقلام را بررسی کرده‌اید و مطمئن هستید پایگاه انتخاب‌شده فقط یک کپی آزمایشیِ جداشده است؟ برنامه نمی‌تواند این موضوع را تشخیص دهد. این اقدام فاکتور رسمی ایجاد نمی‌کند.")
                .setNegativeButton("انصراف", null)
                .setPositiveButton("بله، ادامه آزمایشی", (d, which) -> chooseExperimentalDecision(review, reviewedProfile, generation)).show();
    }
    private void chooseExperimentalDecision(ManagerDecisionRepository.Review review, SqlConnectionConfig.Profile profile, int generation) {
        if (!isDebugPreview() || !viewCurrent(generation)) return;
        final String[] labels = {"تأیید آزمایشی", "رد آزمایشی", "درخواست اصلاح آزمایشی"};
        final ManagerDecisionRepository.Decision[] values = {ManagerDecisionRepository.Decision.APPROVE,
                ManagerDecisionRepository.Decision.REJECT, ManagerDecisionRepository.Decision.REVISION};
        final int[] choice = {-1};
        EditText reason = new EditText(this); reason.setHint("دلیل؛ برای رد و اصلاح الزامی است");
        reason.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(700)});
        AlertDialog form = new AlertDialog.Builder(this).setTitle("تصمیم فقط روی کپی آزمایشی")
                .setSingleChoiceItems(labels, -1, (d, index) -> choice[0] = index).setView(reason)
                .setNegativeButton("انصراف", null).setPositiveButton("ثبت تصمیم آزمایشی", null).create();
        form.setOnShowListener(ignored -> form.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (choice[0] < 0) { reason.setError("نوع تصمیم را انتخاب کنید."); return; }
            final PendingDecision pending;
            try {
                pending = PendingDecision.fromReview(java.util.UUID.randomUUID(), review, values[choice[0]], reason.getText().toString(),
                        profile.host, profile.port, profile.database, profile.user);
            } catch (IllegalArgumentException invalid) { reason.setError("دلیل معتبر وارد کنید؛ برای رد و اصلاح الزامی است."); return; }
            form.dismiss(); submitExperimentalDecision(pending, profile, generation);
        }));
        form.show();
    }
    private void submitExperimentalDecision(PendingDecision pending, SqlConnectionConfig.Profile reviewedProfile, int generation) {
        if (!isDebugPreview() || !viewCurrent(generation)) return;
        if (decisionActionInProgress) { Toast.makeText(this, "درخواست دیگری در حال بررسی است.", Toast.LENGTH_SHORT).show(); return; }
        decisionActionInProgress = true;
        Toast.makeText(this, "در حال ثبت درخواست آزمایشی...", Toast.LENGTH_SHORT).show();
        android.content.Context app = getApplicationContext();
        dataWorker.execute(() -> {
            try {
                SqlConnectionConfig.Profile currentProfile = SqlConnectionConfig.selected(app);
                if (!sameSqlProfile(reviewedProfile, currentProfile)) throw new IllegalStateException("SQL profile changed");
                DecisionCoordinatorFactory.create(app, currentProfile).begin(pending);
                runOnUiThread(() -> { decisionActionInProgress = false; if (viewCurrent(generation)) {
                    new AlertDialog.Builder(this).setTitle("تصمیم آزمایشی ثبت شد")
                            .setMessage("تصمیم در سرور آزمایشی ثبت شد. هیچ فاکتور رسمی ساخته نشده است. برای تازه‌سازی فهرست دوباره دریافت کنید.")
                            .setPositiveButton("باشه", null).show();
                } });
            } catch (Exception error) {
                runOnUiThread(() -> { decisionActionInProgress = false; if (viewCurrent(generation)) {
                    new AlertDialog.Builder(this).setTitle("نتیجه نامشخص یا ثبت‌نشده")
                            .setMessage("نتیجه قطعی مشخص نیست. درخواست جدید نسازید؛ از گزینه بررسی درخواست حل‌نشده استفاده کنید. در صورت خطای تنظیمات یا نبود مجوز، ممکن است اصلاً درخواستی ثبت نشده باشد.")
                            .setPositiveButton("باشه", null).show();
                } });
            }
        });
    }
    private void showDecisionRecovery(int generation) {
        if (!isDebugPreview() || !viewCurrent(generation)) return;
        android.content.Context app = getApplicationContext();
        dataWorker.execute(() -> {
            try {
                PendingDecision pending = new PendingDecisionStore(app).load();
                runOnUiThread(() -> {
                    if (!viewCurrent(generation)) return;
                    if (pending == null) {
                        new AlertDialog.Builder(this).setMessage("درخواست حل‌نشده‌ای در این دستگاه وجود ندارد.").setPositiveButton("بستن", null).show(); return;
                    }
                    String label = pending.decision == ManagerDecisionRepository.Decision.APPROVE ? "تأیید" :
                            pending.decision == ManagerDecisionRepository.Decision.REJECT ? "رد" : "درخواست اصلاح";
                    new AlertDialog.Builder(this).setTitle("درخواست آزمایشی حل‌نشده")
                            .setMessage("پیش‌فاکتور: " + pending.prefactorId + "\nتصمیم: " + label + "\nدلیل: " + (pending.note.isEmpty() ? "—" : pending.note)
                                    + "\nپایگاه: " + pending.database + "\nابتدا وضعیت را بررسی کنید. فقط همان درخواست روی همان پروفایل قابل ارسال مجدد است.")
                            .setPositiveButton("بستن", null)
                            .setNeutralButton("بررسی وضعیت", (d, w) -> runDecisionRecovery(pending, false, generation))
                            .setNegativeButton("ارسال مجدد", (d, w) -> new AlertDialog.Builder(this)
                                    .setMessage("همان درخواست قبلی با همان شناسه روی کپی آزمایشی ارسال شود؟ نتیجه بررسی‌نشده ممکن است قبلاً ثبت شده باشد.")
                                    .setNegativeButton("انصراف", null).setPositiveButton("ارسال مجدد آزمایشی", (x, y) -> runDecisionRecovery(pending, true, generation)).show())
                            .show();
                });
            } catch (Exception error) {
                runOnUiThread(() -> { if (viewCurrent(generation)) new AlertDialog.Builder(this)
                        .setTitle("بازیابی ممکن نیست").setMessage("فایل درخواست یا کلید آن در دسترس نیست. هیچ درخواستی را حذف یا جایگزین نکنید و با مسئول فنی بررسی کنید.")
                        .setPositiveButton("بستن", null).show(); });
            }
        });
    }
    private void runDecisionRecovery(PendingDecision displayed, boolean retry, int generation) {
        if (!isDebugPreview() || !viewCurrent(generation)) return;
        if (decisionActionInProgress) { Toast.makeText(this, "درخواست دیگری در حال بررسی است.", Toast.LENGTH_SHORT).show(); return; }
        decisionActionInProgress = true;
        Toast.makeText(this, "در حال بررسی درخواست آزمایشی...", Toast.LENGTH_SHORT).show();
        android.content.Context app = getApplicationContext();
        dataWorker.execute(() -> {
            try {
                SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                if (profile == null || !displayed.matchesTarget(profile.host, profile.port, profile.database, profile.user))
                    throw new IllegalStateException("SQL target changed");
                PendingDecision actual = new PendingDecisionStore(app).load();
                if (actual == null || !actual.requestId.equals(displayed.requestId)) throw new IllegalStateException("Request changed");
                DecisionRecoveryCoordinator coordinator = DecisionCoordinatorFactory.create(app, profile);
                String result;
                if (retry) { coordinator.retry(); result = "همان درخواست از سرور آزمایشی پاسخ موفق دریافت کرد؛ فاکتور رسمی ساخته نشده است."; }
                else {
                    DecisionRecoveryCoordinator.Reconciliation state = coordinator.reconcile();
                    result = state == DecisionRecoveryCoordinator.Reconciliation.APPLIED_AND_REMOVED
                            ? "ثبت درخواست قبلی تأیید شد؛ فاکتور رسمی ساخته نشده است."
                            : state == DecisionRecoveryCoordinator.Reconciliation.NO_REQUEST
                            ? "درخواست دیگر در دستگاه موجود نیست؛ برای اطمینان با مسئول سرور بررسی کنید."
                            : "ثبت این درخواست در زمان بررسی پیدا نشد؛ این به معنی شکست قطعی نیست. درخواست همچنان نگهداری می‌شود.";
                }
                String message = result;
                runOnUiThread(() -> { decisionActionInProgress = false; if (viewCurrent(generation)) new AlertDialog.Builder(this).setMessage(message).setPositiveButton("بستن", null).show(); });
            } catch (Exception error) {
                runOnUiThread(() -> { decisionActionInProgress = false; if (viewCurrent(generation)) new AlertDialog.Builder(this)
                        .setMessage("نتیجه مشخص نشد؛ درخواست را جایگزین نکنید و پروفایل، مجوز و اتصال آزمایشی را بررسی کنید.")
                        .setPositiveButton("بستن", null).show(); });
            }
        });
    }
    private void visitors() {
        LinearLayout c = card("ویزیتورها", R.drawable.luxe_customers, "نمایش و پیگیری عملکرد تیم فروش");
        line(c, "فهرست ویزیتورها", "دریافت آزمایشی نام و شناسه تا ۲۰۰ مورد؛ نیازمند نصب و مجوز قرارداد سمت سرور است. کارنامه و شاخص عملکرد هنوز متصل نیست.");
        TextView status = text("هنوز فهرستی دریافت نشده است.", 11, muted, false); status.setPadding(dp(4), dp(10), dp(4), dp(4)); c.addView(status);
        TextView load = text("دریافت فهرست ویزیتورها", 13, Color.WHITE, true); load.setGravity(Gravity.CENTER); load.setPadding(dp(12), dp(10), dp(12), dp(10)); load.setMinimumHeight(dp(48));
        load.setBackground(box(Color.parseColor("#116148"), 14, edge)); load.setClickable(true); load.setFocusable(true);
        LinearLayout.LayoutParams loadLp = new LinearLayout.LayoutParams(-1, -2); loadLp.setMargins(0, dp(8), 0, dp(8)); c.addView(load, loadLp);
        LinearLayout results = column(); c.addView(results); int generation = renderGeneration;
        load.setOnClickListener(v -> {
            results.removeAllViews(); load.setEnabled(false); status.setText("در حال بررسی مجوز و دریافت فهرست...");
            android.content.Context app = getApplicationContext();
            dataWorker.execute(() -> {
                try {
                    ManagerVisitorsRepository repo = new ManagerVisitorsRepository(() -> {
                        SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                        if (profile == null) throw new IllegalStateException("SQL profile not configured");
                        return SqlConnectionConfig.connect(profile, null);
                    });
                    List<ManagerVisitorsRepository.Visitor> rows = repo.list();
                    runOnUiThread(() -> {
                        if (!viewCurrent(generation, 2)) return;
                        load.setEnabled(true); status.setText(rows.isEmpty() ? "ویزیتوری یافت نشد." : "تعداد دریافتی: " + rows.size() + " • حداکثر ۲۰۰ مورد نخست بر اساس شناسه");
                        for (ManagerVisitorsRepository.Visitor row : rows) line(results, display(row.name), "شناسه: " + row.id + " • مقدار وضعیت در سرور: " + display(row.active));
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> { if (viewCurrent(generation, 2)) { load.setEnabled(true); status.setText("دریافت انجام نشد؛ اتصال، نصب قرارداد و مجوز سرور را بررسی کنید."); } });
                }
            });
        });
        LinearLayout goal = card("اهداف و عملکرد", R.drawable.sales_goal, "مقایسه نتیجه با هدف معتبر");
        line(goal, "تعریف اهداف", "خواندن آزمایشی حداکثر ۲۰۰ هدف آخر؛ شناسه‌ها و وضعیت به صورت خام نشان داده می‌شوند. محاسبه عملکرد و درصد تحقق هنوز فعال نیست.");
        TextView goalsStatus = text("هنوز هدفی دریافت نشده است.", 11, muted, false); goalsStatus.setPadding(dp(4), dp(10), dp(4), dp(4)); goal.addView(goalsStatus);
        TextView loadGoals = text("دریافت اهداف ثبت‌شده", 13, Color.WHITE, true); loadGoals.setGravity(Gravity.CENTER); loadGoals.setPadding(dp(12), dp(10), dp(12), dp(10)); loadGoals.setMinimumHeight(dp(48));
        loadGoals.setBackground(box(Color.parseColor("#116148"), 14, edge)); loadGoals.setClickable(true); loadGoals.setFocusable(true);
        LinearLayout.LayoutParams goalLp = new LinearLayout.LayoutParams(-1, -2); goalLp.setMargins(0, dp(8), 0, dp(8)); goal.addView(loadGoals, goalLp);
        LinearLayout goalResults = column(); goal.addView(goalResults);
        loadGoals.setOnClickListener(v -> {
            goalResults.removeAllViews(); loadGoals.setEnabled(false); goalsStatus.setText("در حال بررسی مجوز و دریافت اهداف...");
            android.content.Context app = getApplicationContext();
            dataWorker.execute(() -> {
                try {
                    ManagerGoalsRepository repo = new ManagerGoalsRepository(() -> {
                        SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                        if (profile == null) throw new IllegalStateException("SQL profile not configured");
                        return SqlConnectionConfig.connect(profile, null);
                    });
                    List<ManagerGoalsRepository.Goal> rows = repo.list();
                    runOnUiThread(() -> {
                        if (!viewCurrent(generation, 2)) return;
                        loadGoals.setEnabled(true); goalsStatus.setText(rows.isEmpty() ? "هدفی یافت نشد." : "تعداد دریافتی: " + rows.size() + " • حداکثر ۲۰۰ هدف آخر بر اساس شناسه");
                        for (ManagerGoalsRepository.Goal row : rows) line(goalResults, "ویزیتور: " + display(row.visitorName) + " • شناسه: " + display(row.visitorId),
                                "شناسه هدف: " + row.id + " • بازه: " + display(row.periodId) + " • وضعیت خام: " + display(row.active)
                                + "\nمبلغ هدف: " + amount(row.amount) + " • تعداد هدف: " + amount(row.quantity)
                                + "\nشناسه گروه مشتری: " + display(row.customerGroup) + " • گروه کالا: " + display(row.productGroup) + " • انبار: " + display(row.inventory)
                                + "\nاستان: " + display(row.province) + " • شهر: " + display(row.city) + " • منطقه: " + display(row.region) + " • مسیر: " + display(row.path)
                                + "\nسیستم: " + display(row.system) + " • دوره: " + display(row.quarter) + " • واحدها و معنی شناسه‌ها طبق دیتابیس است.");
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> { if (viewCurrent(generation, 2)) { loadGoals.setEnabled(true); goalsStatus.setText("دریافت انجام نشد؛ اتصال، نصب قرارداد و مجوز سرور را بررسی کنید."); } });
                }
            });
        });
        LinearLayout route = card("برنامه بازدید و مسیر", R.drawable.sales_route, "پیگیری میدانی با مجوز مربوط");
        line(route, "نتایج بازدید", "حداکثر ۲۰۰ مورد آخر. محل ذخیره‌شده هر بازدید به درخواست شما و با مجوز جداگانه دریافت می‌شود؛ موقعیت زنده یا ردیابی نیست و صحت مختصات تضمین نمی‌شود.");
        TextView visitStatus = text("هنوز فهرستی دریافت نشده است.", 11, muted, false); visitStatus.setPadding(dp(4), dp(10), dp(4), dp(4)); route.addView(visitStatus);
        TextView loadVisits = text("دریافت نتایج بازدید", 13, Color.WHITE, true); loadVisits.setGravity(Gravity.CENTER); loadVisits.setPadding(dp(12), dp(10), dp(12), dp(10)); loadVisits.setMinimumHeight(dp(48));
        loadVisits.setBackground(box(Color.parseColor("#116148"), 14, edge)); loadVisits.setClickable(true); loadVisits.setFocusable(true);
        LinearLayout.LayoutParams visitLp = new LinearLayout.LayoutParams(-1, -2); visitLp.setMargins(0, dp(8), 0, dp(8)); route.addView(loadVisits, visitLp);
        LinearLayout visitResults = column(); route.addView(visitResults);
        TextView routesStatus = text("هنوز برنامه‌ای دریافت نشده است.", 11, muted, false); routesStatus.setPadding(dp(4), dp(10), dp(4), dp(4)); route.addView(routesStatus);
        TextView loadRoutes = text("دریافت برنامه‌های مسیر", 13, Color.WHITE, true); loadRoutes.setGravity(Gravity.CENTER); loadRoutes.setPadding(dp(12), dp(10), dp(12), dp(10)); loadRoutes.setMinimumHeight(dp(48));
        loadRoutes.setBackground(box(Color.parseColor("#116148"), 14, edge)); loadRoutes.setClickable(true); loadRoutes.setFocusable(true);
        LinearLayout.LayoutParams routesLp = new LinearLayout.LayoutParams(-1, -2); routesLp.setMargins(0, dp(8), 0, dp(8)); route.addView(loadRoutes, routesLp);
        LinearLayout routeResults = column(); route.addView(routeResults);
        loadRoutes.setOnClickListener(v -> {
            routeResults.removeAllViews(); loadRoutes.setEnabled(false); routesStatus.setText("در حال بررسی مجوز و دریافت برنامه...");
            android.content.Context app = getApplicationContext();
            dataWorker.execute(() -> {
                try {
                    ManagerRoutesRepository repo = new ManagerRoutesRepository(() -> {
                        SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                        if (profile == null) throw new IllegalStateException("SQL profile not configured");
                        return SqlConnectionConfig.connect(profile, null);
                    });
                    List<ManagerRoutesRepository.Route> rows = repo.list();
                    runOnUiThread(() -> {
                        if (!viewCurrent(generation, 2)) return;
                        loadRoutes.setEnabled(true); routesStatus.setText(rows.isEmpty() ? "برنامه مسیری یافت نشد." : "حداکثر ۲۰۰ برنامه آخر بر اساس شناسه؛ تاریخ به‌صورت خام نمایش داده می‌شود.");
                        for (ManagerRoutesRepository.Route row : rows) line(routeResults, "مسیر: " + display(row.routeName) + " • شناسه: " + display(row.routeId),
                                "ویزیتور: " + display(row.visitorName) + " • شناسه: " + display(row.visitorId) + "\nتاریخ خام: " + display(row.date)
                                + " • شناسه شهر: " + display(row.city) + " • منطقه: " + display(row.region) + " • دوره: " + display(row.quarter));
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> { if (viewCurrent(generation, 2)) { loadRoutes.setEnabled(true); routesStatus.setText("دریافت انجام نشد؛ اتصال، نصب قرارداد و مجوز سرور را بررسی کنید."); } });
                }
            });
        });
        loadVisits.setOnClickListener(v -> {
            visitResults.removeAllViews(); loadVisits.setEnabled(false); visitStatus.setText("در حال بررسی مجوز و دریافت فهرست...");
            android.content.Context app = getApplicationContext();
            dataWorker.execute(() -> {
                try {
                    ManagerVisitsRepository repo = new ManagerVisitsRepository(() -> {
                        SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                        if (profile == null) throw new IllegalStateException("SQL profile not configured");
                        return SqlConnectionConfig.connect(profile, null);
                    });
                    List<ManagerVisitsRepository.Visit> rows = repo.list();
                    runOnUiThread(() -> {
                        if (!viewCurrent(generation, 2)) return;
                        loadVisits.setEnabled(true); visitStatus.setText(rows.isEmpty() ? "بازدیدی یافت نشد." : "تعداد دریافتی: " + rows.size() + " • حداکثر ۲۰۰ مورد آخر بر اساس شناسه");
                        for (ManagerVisitsRepository.Visit row : rows) visitLocationRow(visitResults, row, generation);
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> { if (viewCurrent(generation, 2)) { loadVisits.setEnabled(true); visitStatus.setText("دریافت انجام نشد؛ اتصال، نصب قرارداد و مجوز سرور را بررسی کنید."); } });
                }
            });
        });
    }
    private void visitLocationRow(LinearLayout results, ManagerVisitsRepository.Visit row, int generation) {
        TextView item = text("مشتری: " + display(row.customer) + "\nویزیتور: " + display(row.visitor)
                + " • نتیجه: " + display(row.result) + "\nتاریخ ثبت: " + display(row.createdAt) + "\nبررسی محل ثبت‌شده  ‹", 12, ink, false);
        item.setPadding(dp(12), dp(10), dp(12), dp(10)); item.setMinimumHeight(dp(52)); item.setBackground(box(bg, 14, edge));
        item.setClickable(true); item.setFocusable(true); item.setOnClickListener(v -> showVisitLocation(row.id, generation));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, dp(8), 0, 0); results.addView(item, lp);
    }
    private void showVisitLocation(long id, int generation) {
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("محل ثبت‌شده بازدید " + id)
                .setMessage("در حال دریافت مختصات ذخیره‌شده...")
                .setPositiveButton("بستن", null).setNeutralButton("بازکردن نقشه", null).create();
        dialog.show(); dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);
        android.content.Context app = getApplicationContext();
        dataWorker.execute(() -> {
            try {
                ManagerVisitLocationRepository repo = new ManagerVisitLocationRepository(() -> {
                    SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                    if (profile == null) throw new IllegalStateException("SQL profile not configured");
                    return SqlConnectionConfig.connect(profile, null);
                });
                ManagerVisitLocationRepository.Coordinates coordinates = repo.get(id);
                runOnUiThread(() -> {
                    if (!viewCurrent(generation, 2) || !dialog.isShowing()) return;
                    if (coordinates == null) { dialog.setMessage("بازدید پیدا نشد یا مختصات کامل ذخیره نشده است."); return; }
                    String lat = Double.toString(coordinates.latitude), lng = Double.toString(coordinates.longitude);
                    dialog.setMessage("عرض: " + lat + "\nطول: " + lng
                            + "\nاین مختصات قبلاً ثبت شده‌اند؛ موقعیت زنده نیستند و دقت یا صحت آن‌ها تأیید نشده است.");
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(true);
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> new AlertDialog.Builder(this)
                            .setTitle("باز کردن برنامه نقشه")
                            .setMessage("مختصات این بازدید به برنامه نقشه انتخابی فرستاده می‌شود و آن برنامه ممکن است آن‌ها را به سرویس دیگری ارسال کند. ادامه می‌دهید؟")
                            .setNegativeButton("انصراف", null).setPositiveButton("باز کردن نقشه", (d, w) -> {
                                try {
                                    Uri uri = Uri.parse("geo:" + lat + "," + lng + "?q=" + lat + "," + lng);
                                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                                } catch (Exception unavailable) {
                                    Toast.makeText(this, "برنامه نقشه قابل استفاده پیدا نشد.", Toast.LENGTH_LONG).show();
                                }
                            }).show());
                });
            } catch (Exception error) {
                runOnUiThread(() -> { if (viewCurrent(generation, 2) && dialog.isShowing())
                    dialog.setMessage("محل دریافت نشد؛ اتصال، مجوز مستقل موقعیت و اعتبار مختصات را با مسئول سرور بررسی کنید."); });
            }
        });
    }
    private void reports() {
        LinearLayout c = card("گزارش‌های فروش", R.drawable.luxe_insights, "گزارش پیش‌فاکتور و عملکرد ویزیتورها");
        line(c, "خلاصه آزمایشی پیش‌فاکتورها", "همه وضعیت‌ها، شامل پیش‌نویس‌ها؛ این مبلغ فروش قطعی یا فاکتور رسمی نیست. نیازمند نصب قرارداد و مجوز سمت سرور است.");
        line(c, "خروجی خلاصه", "پس از دریافت گزارش، می‌توانید فایل CSV را در محل انتخابی خود ذخیره کنید. گزارش بازه‌ای و خروجی سایر بخش‌ها هنوز فعال نیستند.");
        TextView status = text("هنوز گزارشی دریافت نشده است.", 11, muted, false); status.setPadding(dp(4), dp(10), dp(4), dp(4)); c.addView(status);
        TextView load = text("دریافت خلاصه پیش‌فاکتورها", 13, Color.WHITE, true); load.setGravity(Gravity.CENTER); load.setPadding(dp(12), dp(10), dp(12), dp(10)); load.setMinimumHeight(dp(48));
        load.setBackground(box(Color.parseColor("#116148"), 14, edge)); load.setClickable(true); load.setFocusable(true);
        LinearLayout.LayoutParams loadLp = new LinearLayout.LayoutParams(-1, -2); loadLp.setMargins(0, dp(8), 0, dp(8)); c.addView(load, loadLp);
        LinearLayout results = column(); c.addView(results); int generation = renderGeneration;
        load.setOnClickListener(v -> {
            results.removeAllViews(); load.setEnabled(false); status.setText("در حال بررسی مجوز و دریافت گزارش...");
            android.content.Context app = getApplicationContext();
            dataWorker.execute(() -> {
                try {
                    ManagerSummaryRepository repo = new ManagerSummaryRepository(() -> {
                        SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                        if (profile == null) throw new IllegalStateException("SQL profile not configured");
                        return SqlConnectionConfig.connect(profile, null);
                    });
                    ManagerSummaryRepository.Summary summary = repo.read();
                    runOnUiThread(() -> {
                        if (!viewCurrent(generation, 3)) return;
                        load.setEnabled(true); status.setText("خلاصه کل موارد ذخیره‌شده، بدون فیلتر تاریخ یا وضعیت");
                        line(results, "تعداد پیش‌فاکتورها", Long.toString(summary.totalCount));
                        line(results, "جمع مبلغ‌های ثبت‌شده", amount(summary.sum) + " • تعداد مبالغ مشخص: " + summary.amountCount + " از " + summary.totalCount + "\nواحد مبلغ طبق دیتابیس است؛ فروش قطعی نیست.");
                        TextView export = text("ذخیره خلاصه به صورت CSV", 13, Color.WHITE, true); export.setGravity(Gravity.CENTER); export.setPadding(dp(12), dp(10), dp(12), dp(10)); export.setMinimumHeight(dp(48));
                        export.setBackground(box(Color.parseColor("#116148"), 14, edge)); export.setClickable(true); export.setFocusable(true); export.setOnClickListener(v2 -> exportSummary(summary));
                        LinearLayout.LayoutParams exportLp = new LinearLayout.LayoutParams(-1, -2); exportLp.setMargins(0, dp(10), 0, 0); results.addView(export, exportLp);
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> { if (viewCurrent(generation, 3)) { load.setEnabled(true); status.setText("دریافت انجام نشد؛ اتصال، نصب قرارداد و مجوز سرور را بررسی کنید."); } });
                }
            });
        });
        LinearLayout goods = card("تحلیل کالا و فرصت", R.drawable.sales_product, "کالاهای پرفروش و مشتریان قابل پیگیری");
        line(goods, "اقلام پیش‌فاکتورها", "همه وضعیت‌ها از جمله پیش‌نویس؛ ۵۰ گروه اول بر اساس جمع مبلغ‌های ثبت‌شده. فروش قطعی نیست و واحد مبلغ از دیتابیس است.");
        TextView goodsStatus = text("هنوز گزارشی دریافت نشده است.", 11, muted, false); goodsStatus.setPadding(dp(4), dp(10), dp(4), dp(4)); goods.addView(goodsStatus);
        TextView loadGoods = text("دریافت تحلیل اقلام", 13, Color.WHITE, true); loadGoods.setGravity(Gravity.CENTER); loadGoods.setPadding(dp(12), dp(10), dp(12), dp(10)); loadGoods.setMinimumHeight(dp(48));
        loadGoods.setBackground(box(Color.parseColor("#116148"), 14, edge)); loadGoods.setClickable(true); loadGoods.setFocusable(true);
        LinearLayout.LayoutParams goodsLp = new LinearLayout.LayoutParams(-1, -2); goodsLp.setMargins(0, dp(8), 0, dp(8)); goods.addView(loadGoods, goodsLp);
        LinearLayout goodsResults = column(); goods.addView(goodsResults);
        loadGoods.setOnClickListener(v -> {
            goodsResults.removeAllViews(); loadGoods.setEnabled(false); goodsStatus.setText("در حال بررسی مجوز و دریافت گزارش...");
            android.content.Context app = getApplicationContext();
            dataWorker.execute(() -> {
                try {
                    ManagerProductsRepository repo = new ManagerProductsRepository(() -> {
                        SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                        if (profile == null) throw new IllegalStateException("SQL profile not configured");
                        return SqlConnectionConfig.connect(profile, null);
                    });
                    List<ManagerProductsRepository.Product> rows = repo.list();
                    runOnUiThread(() -> {
                        if (!viewCurrent(generation, 3)) return;
                        loadGoods.setEnabled(true); goodsStatus.setText(rows.isEmpty() ? "قلمی یافت نشد." : "حداکثر ۵۰ گروه • مرتب بر اساس جمع مبالغ موجود، نه فروش قطعی");
                        for (ManagerProductsRepository.Product row : rows) line(goodsResults, display(row.name) + " • کد: " + display(row.code),
                                "مقدار: " + amount(row.quantitySum) + " " + display(row.unit) + " (" + row.quantities + " از " + row.lines + " ردیف)\n"
                                + "مبلغ: " + amount(row.amountSum) + " (" + row.amounts + " از " + row.lines + " ردیف)");
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> { if (viewCurrent(generation, 3)) { loadGoods.setEnabled(true); goodsStatus.setText("دریافت انجام نشد؛ اتصال، نصب قرارداد و مجوز سرور را بررسی کنید."); } });
                }
            });
        });
    }
    private void more() {
        LinearLayout customers = card("مشتریان و فرصت‌ها", R.drawable.tool_customer, "آخرین خرید و پیگیری مشتری");
        line(customers, "فهرست مشتریان", "خواندن آزمایشی نام و کد تا ۲۰۰ مشتری؛ نیازمند نصب قرارداد و مجوز اختصاصی سرور است. یادآوری و ثبت فرصت هنوز فعال نیست.");
        TextView customerStatus = text("هنوز فهرستی دریافت نشده است.", 11, muted, false); customerStatus.setPadding(dp(4), dp(10), dp(4), dp(4)); customers.addView(customerStatus);
        TextView loadCustomers = text("دریافت فهرست مشتریان", 13, Color.WHITE, true); loadCustomers.setGravity(Gravity.CENTER); loadCustomers.setPadding(dp(12), dp(10), dp(12), dp(10)); loadCustomers.setMinimumHeight(dp(48));
        loadCustomers.setBackground(box(Color.parseColor("#116148"), 14, edge)); loadCustomers.setClickable(true); loadCustomers.setFocusable(true);
        LinearLayout.LayoutParams loadLp = new LinearLayout.LayoutParams(-1, -2); loadLp.setMargins(0, dp(8), 0, dp(8)); customers.addView(loadCustomers, loadLp);
        LinearLayout customerResults = column(); customers.addView(customerResults); int generation = renderGeneration;
        loadCustomers.setOnClickListener(v -> {
            customerResults.removeAllViews(); loadCustomers.setEnabled(false); customerStatus.setText("در حال بررسی مجوز و دریافت فهرست...");
            android.content.Context app = getApplicationContext();
            dataWorker.execute(() -> {
                try {
                    ManagerCustomersRepository repo = new ManagerCustomersRepository(() -> {
                        SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                        if (profile == null) throw new IllegalStateException("SQL profile not configured");
                        return SqlConnectionConfig.connect(profile, null);
                    });
                    List<ManagerCustomersRepository.Customer> rows = repo.list();
                    runOnUiThread(() -> {
                        if (!viewCurrent(generation, 4)) return;
                        loadCustomers.setEnabled(true); customerStatus.setText(rows.isEmpty() ? "مشتری‌ای یافت نشد." : "تعداد دریافتی: " + rows.size() + " • حداکثر ۲۰۰ مورد نخست بر اساس شناسه");
                        for (ManagerCustomersRepository.Customer row : rows) line(customerResults, display(row.name), "شناسه: " + row.id + " • کد: " + display(row.code) + " • وضعیت خام: " + display(row.active));
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> { if (viewCurrent(generation, 4)) { loadCustomers.setEnabled(true); customerStatus.setText("دریافت انجام نشد؛ اتصال، نصب قرارداد و مجوز سرور را بررسی کنید."); } });
                }
            });
        });
        line(customers, "درخواست‌های مشتری ویزیتورها", "حداکثر ۲۰۰ درخواست آخر؛ فقط خواندنی و بدون اطلاعات تماس یا یادداشت. وضعیت خام است؛ درخواست به معنای مشتری تأییدشده یا فرصت فروش قطعی نیست.");
        TextView requestStatus = text("هنوز درخواستی دریافت نشده است.", 11, muted, false); requestStatus.setPadding(dp(4), dp(10), dp(4), dp(4)); customers.addView(requestStatus);
        TextView loadRequests = text("دریافت درخواست‌های مشتری", 13, Color.WHITE, true); loadRequests.setGravity(Gravity.CENTER); loadRequests.setPadding(dp(12), dp(10), dp(12), dp(10)); loadRequests.setMinimumHeight(dp(48));
        loadRequests.setBackground(box(Color.parseColor("#116148"), 14, edge)); loadRequests.setClickable(true); loadRequests.setFocusable(true);
        LinearLayout.LayoutParams requestLp = new LinearLayout.LayoutParams(-1, -2); requestLp.setMargins(0, dp(8), 0, dp(8)); customers.addView(loadRequests, requestLp);
        LinearLayout requestResults = column(); customers.addView(requestResults);
        loadRequests.setOnClickListener(v -> {
            requestResults.removeAllViews(); loadRequests.setEnabled(false); requestStatus.setText("در حال بررسی مجوز و دریافت درخواست‌ها...");
            android.content.Context app = getApplicationContext();
            dataWorker.execute(() -> {
                try {
                    ManagerCustomerRequestsRepository repo = new ManagerCustomerRequestsRepository(() -> {
                        SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                        if (profile == null) throw new IllegalStateException("SQL profile not configured");
                        return SqlConnectionConfig.connect(profile, null);
                    });
                    List<ManagerCustomerRequestsRepository.Request> requests = repo.list();
                    runOnUiThread(() -> {
                        if (!viewCurrent(generation, 4)) return;
                        loadRequests.setEnabled(true); requestStatus.setText(requests.isEmpty() ? "درخواستی یافت نشد." : "تعداد دریافتی: " + requests.size() + " • حداکثر ۲۰۰ درخواست آخر");
                        for (ManagerCustomerRequestsRepository.Request request : requests) line(requestResults, "درخواست: " + display(request.customerName),
                                "شناسه: " + request.id + " • وضعیت خام: " + display(request.status) + "\nویزیتور: " + display(request.visitorName) + " • نام کاربری: " + display(request.visitorUsername) + "\nتاریخ ثبت: " + display(request.createdAt));
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> { if (viewCurrent(generation, 4)) { loadRequests.setEnabled(true); requestStatus.setText("دریافت انجام نشد؛ اتصال، نصب قرارداد و مجوز مستقل سرور را بررسی کنید."); } });
                }
            });
        });
        LinearLayout team = card("همکاری با ویزیتورها", R.drawable.sales_team, "یادداشت و درخواست اصلاح");
        line(team, "گزارش روزانه", "فقط خواندن ۱۰۰ گزارش آخر؛ متن‌های بلند کوتاه و مشخص می‌شوند. ارسال پیام و ثبت تصمیم هنوز فعال نیست.");
        TextView dailyStatus = text("هنوز گزارشی دریافت نشده است.", 11, muted, false); dailyStatus.setPadding(dp(4), dp(10), dp(4), dp(4)); team.addView(dailyStatus);
        TextView loadDaily = text("دریافت گزارش‌های روزانه", 13, Color.WHITE, true); loadDaily.setGravity(Gravity.CENTER); loadDaily.setPadding(dp(12), dp(10), dp(12), dp(10)); loadDaily.setMinimumHeight(dp(48));
        loadDaily.setBackground(box(Color.parseColor("#116148"), 14, edge)); loadDaily.setClickable(true); loadDaily.setFocusable(true);
        LinearLayout.LayoutParams dailyLp = new LinearLayout.LayoutParams(-1, -2); dailyLp.setMargins(0, dp(8), 0, dp(8)); team.addView(loadDaily, dailyLp);
        LinearLayout dailyResults = column(); team.addView(dailyResults);
        loadDaily.setOnClickListener(v -> {
            dailyResults.removeAllViews(); loadDaily.setEnabled(false); dailyStatus.setText("در حال بررسی مجوز و دریافت گزارش‌ها...");
            android.content.Context app = getApplicationContext();
            dataWorker.execute(() -> {
                try {
                    ManagerDayReportsRepository repo = new ManagerDayReportsRepository(() -> {
                        SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                        if (profile == null) throw new IllegalStateException("SQL profile not configured");
                        return SqlConnectionConfig.connect(profile, null);
                    });
                    List<ManagerDayReportsRepository.Report> rows = repo.list();
                    runOnUiThread(() -> {
                        if (!viewCurrent(generation, 4)) return;
                        loadDaily.setEnabled(true); dailyStatus.setText(rows.isEmpty() ? "گزارشی یافت نشد." : "حداکثر ۱۰۰ گزارش آخر بر اساس شناسه • گزارش‌های بلند کوتاه شده‌اند.");
                        for (ManagerDayReportsRepository.Report row : rows) line(dailyResults, "ویزیتور: " + display(row.visitor) + " • شناسه: " + display(row.visitorId),
                                "تاریخ ثبت: " + display(row.createdAt) + "\n" + display(row.excerpt) + (row.truncated ? "\n[متن کامل نیست؛ بیش از حد نمایش است]" : ""));
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> { if (viewCurrent(generation, 4)) { loadDaily.setEnabled(true); dailyStatus.setText("دریافت انجام نشد؛ اتصال، نصب قرارداد و مجوز سرور را بررسی کنید."); } });
                }
            });
        });
        TextView messagesStatus = text("هنوز پیامی دریافت نشده است.", 11, muted, false); messagesStatus.setPadding(dp(4), dp(10), dp(4), dp(4)); team.addView(messagesStatus);
        TextView loadMessages = text("دریافت پیام‌های مشترک", 13, Color.WHITE, true); loadMessages.setGravity(Gravity.CENTER); loadMessages.setPadding(dp(12), dp(10), dp(12), dp(10)); loadMessages.setMinimumHeight(dp(48));
        loadMessages.setBackground(box(Color.parseColor("#116148"), 14, edge)); loadMessages.setClickable(true); loadMessages.setFocusable(true);
        LinearLayout.LayoutParams messageLp = new LinearLayout.LayoutParams(-1, -2); messageLp.setMargins(0, dp(8), 0, dp(8)); team.addView(loadMessages, messageLp);
        LinearLayout messagesResults = column(); team.addView(messagesResults);
        line(team, "پیام‌های مشترک", "فقط خواندن؛ تا ۱۰۰ مورد شامل پیام‌های سنجاق‌شده. پیوست‌ها دریافت نمی‌شوند و ارسال پیام هنوز فعال نیست.");
        loadMessages.setOnClickListener(v -> {
            messagesResults.removeAllViews(); loadMessages.setEnabled(false); messagesStatus.setText("در حال بررسی مجوز و دریافت پیام‌ها...");
            android.content.Context app = getApplicationContext();
            dataWorker.execute(() -> {
                try {
                    ManagerMessagesRepository repo = new ManagerMessagesRepository(() -> {
                        SqlConnectionConfig.Profile profile = SqlConnectionConfig.selected(app);
                        if (profile == null) throw new IllegalStateException("SQL profile not configured");
                        return SqlConnectionConfig.connect(profile, null);
                    });
                    List<ManagerMessagesRepository.Message> rows = repo.list();
                    runOnUiThread(() -> {
                        if (!viewCurrent(generation, 4)) return;
                        loadMessages.setEnabled(true); messagesStatus.setText(rows.isEmpty() ? "پیامی یافت نشد." : "حداکثر ۱۰۰ پیام؛ سنجاق‌شده‌ها ابتدا، سپس جدیدترین بر اساس زمان سرور.");
                        for (ManagerMessagesRepository.Message row : rows) line(messagesResults,
                                (row.pinned ? "سنجاق‌شده • " : "") + display(row.displayName) + " • " + display(row.sender),
                                "زمان ثبت: " + display(row.createdAt) + " • نوع خام: " + display(row.kind) + "\n" + display(row.excerpt)
                                + (row.truncated ? "\n[متن کامل نیست؛ بیش از حد نمایش است]" : ""));
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> { if (viewCurrent(generation, 4)) { loadMessages.setEnabled(true); messagesStatus.setText("دریافت انجام نشد؛ اتصال، نصب قرارداد و مجوز سرور را بررسی کنید."); } });
                }
            });
        });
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
