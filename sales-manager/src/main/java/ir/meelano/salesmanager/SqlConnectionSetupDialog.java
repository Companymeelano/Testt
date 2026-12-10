package ir.meelano.salesmanager;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.content.res.ColorStateList;
import android.view.View;
import android.view.ViewGroup;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** First-run and recovery setup for direct SQL Server connectivity. */
final class SqlConnectionSetupDialog {
    private SqlConnectionSetupDialog() { }

    static void show(Activity activity, boolean light, Typeface font, Runnable onSaved) {
        if (activity == null || activity.isFinishing()) return;
        SqlConnectionConfig.Profile draft = SqlConnectionConfig.draft(activity);
        final int surface = light ? Color.rgb(250, 253, 248) : Color.rgb(17, 47, 40);
        final int fieldSurface = light ? Color.rgb(238, 247, 239) : Color.rgb(24, 62, 52);
        final int textColor = light ? Color.rgb(12, 43, 31) : Color.rgb(248, 250, 240);
        final int muted = light ? Color.rgb(72, 101, 83) : Color.rgb(187, 208, 192);
        final int accent = light ? Color.rgb(7, 104, 70) : Color.rgb(213, 178, 105);
        final int onAccent = light ? Color.WHITE : Color.rgb(20, 31, 22);
        final int theme = light ? android.R.style.Theme_Material_Light_Dialog_Alert : android.R.style.Theme_Material_Dialog_Alert;
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(activity, 18);
        form.setPadding(pad, dp(activity, 8), pad, dp(activity, 8));
        form.setBackgroundColor(surface);

        TextView intro = new TextView(activity);
        intro.setText("سرور و پورت اختصاصی را وارد کنید، فهرست دیتابیس‌ها را دریافت و یکی را انتخاب کنید. ارتباط مستقیم SQL لزوماً امن یا رمزنگاری‌شده نیست؛ از VPN معتبر یا شبکه محافظت‌شده استفاده کنید.");
        intro.setTextSize(13);
        intro.setTextColor(muted);
        intro.setTypeface(font);
        intro.setLineSpacing(dp(activity, 3), 1.05f);
        intro.setGravity(Gravity.RIGHT);
        form.addView(intro, lp());

        EditText host = field(activity, "نام یا IP سرور", draft.host,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText port = field(activity, "پورت SQL (پیش‌فرض ۱۴۳۳)",
                draft.port == SqlConnectionConfig.DEFAULT_PORT ? "1433" : String.valueOf(draft.port),
                InputType.TYPE_CLASS_NUMBER);
        EditText username = field(activity, "نام کاربری SQL", SqlConnectionConfig.savedUsername(activity),
                InputType.TYPE_CLASS_TEXT);
        EditText password = field(activity, "رمز SQL (فقط یک‌بار روی این دستگاه)",
                SqlConnectionConfig.savedPassword(activity),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        addField(activity, form, "نام یا IP سرور", host, font, textColor, muted, fieldSurface, accent, true);
        addField(activity, form, "پورت SQL", port, font, textColor, muted, fieldSurface, accent, true);
        addField(activity, form, "نام کاربری SQL", username, font, textColor, muted, fieldSurface, accent, true);
        addField(activity, form, "رمز SQL", password, font, textColor, muted, fieldSurface, accent, true);

        TextView routeLabel = new TextView(activity);
        routeLabel.setText("نوع آدرس (برای ذخیره در پروفایل درست)");
        routeLabel.setTextSize(12);
        routeLabel.setTextColor(textColor);
        routeLabel.setTypeface(font, Typeface.BOLD);
        routeLabel.setGravity(Gravity.RIGHT);
        form.addView(routeLabel, lp());
        Spinner route = new Spinner(activity);
        ArrayAdapter<String> routes = themedAdapter(activity, new ArrayList<>(java.util.Arrays.asList(
                "تشخیص خودکار", "سرور داخل شبکه", "IP عمومی / خارج شبکه")), font, textColor, surface);
        styleSpinner(activity, route, fieldSurface, accent, surface);
        route.setAdapter(routes);
        route.setSelection("wan".equals(draft.kind) ? 2 : 0);
        form.addView(route, lp());

        Spinner databases = new Spinner(activity);
        List<String> dbNames = new ArrayList<>();
        dbNames.add("— ابتدا فهرست دیتابیس‌ها را دریافت کنید —");
        ArrayAdapter<String> dbAdapter = themedAdapter(activity, dbNames, font, textColor, surface);
        styleSpinner(activity, databases, fieldSurface, accent, surface);
        databases.setAdapter(dbAdapter);
        TextView dbLabel = new TextView(activity);
        dbLabel.setText("پایگاه داده");
        dbLabel.setTextSize(12);
        dbLabel.setTextColor(textColor);
        dbLabel.setTypeface(font, Typeface.BOLD);
        dbLabel.setGravity(Gravity.RIGHT);
        form.addView(dbLabel, lp());
        form.addView(databases, lp());

        TextView status = new TextView(activity);
        status.setTextSize(12);
        status.setTextColor(textColor);
        status.setTypeface(font);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setGravity(Gravity.RIGHT);
        form.addView(status, lp());

        Button scan = new Button(activity);
        scan.setText("پیدا کردن سرورهای شبکهٔ محلی");
        styleAction(activity, scan, font, fieldSurface, accent);
        form.addView(scan, lp());
        Button list = new Button(activity);
        list.setText("اتصال و نمایش دیتابیس‌ها");
        styleAction(activity, list, font, accent, onAccent);
        form.addView(list, lp());

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.addView(form);

        TextView title = new TextView(activity);
        title.setText("تنظیم سرور و پایگاه داده");
        title.setTextSize(18);
        title.setTypeface(font, Typeface.BOLD);
        title.setTextColor(textColor);
        title.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        title.setPadding(pad, dp(activity, 18), pad, dp(activity, 8));
        title.setBackgroundColor(surface);
        AlertDialog dialog = new AlertDialog.Builder(activity, theme)
                .setCustomTitle(title)
                .setView(scroll)
                .setNegativeButton("انصراف", null)
                .setPositiveButton("آزمون و ذخیره", null)
                .create();
        ExecutorService worker = Executors.newSingleThreadExecutor();
        final List<String> loadedNames = new ArrayList<>();
        final long[] inputVersion = {0};
        final java.util.concurrent.atomic.AtomicBoolean dialogActive = new java.util.concurrent.atomic.AtomicBoolean(true);
        TextWatcher invalidate = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                inputVersion[0]++;
                loadedNames.clear();
                dbNames.clear();
                dbNames.add("— ابتدا فهرست دیتابیس‌ها را دریافت کنید —");
                dbAdapter.notifyDataSetChanged();
                databases.setSelection(0);
            }
            @Override public void afterTextChanged(Editable text) { }
        };
        host.addTextChangedListener(invalidate);
        port.addTextChangedListener(invalidate);
        username.addTextChangedListener(invalidate);
        password.addTextChangedListener(invalidate);
        dialog.setOnDismissListener(ignored -> { dialogActive.set(false); worker.shutdownNow(); });
        dialog.setOnShowListener(ignored -> {
            if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawable(shape(activity, surface, accent, 22));
            Button cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            cancel.setTextColor(accent);
            cancel.setTypeface(font, Typeface.BOLD);
            Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            save.setTextColor(accent);
            save.setTypeface(font, Typeface.BOLD);
            save.setOnClickListener(v -> {
                if (loadedNames.isEmpty() || databases.getSelectedItemPosition() <= 0) {
                    status.setText("ابتدا دیتابیس را از فهرست انتخاب کنید.");
                    return;
                }
                String h = host.getText().toString().trim();
                int p = ConnectionSetupInputs.port(port.getText().toString());
                String u = username.getText().toString().trim();
                String secret = password.getText().toString();
                String db = loadedNames.get(databases.getSelectedItemPosition() - 1);
                String routeValue = route.getSelectedItemPosition() == 1 ? "lan"
                        : route.getSelectedItemPosition() == 2 ? "wan" : "auto";
                if (!SqlConnectionConfig.validHost(h) || !SqlConnectionConfig.validPort(p) || u.isEmpty() || secret.isEmpty()) {
                    status.setText("نام سرور، نام کاربری و رمز را کامل و معتبر وارد کنید.");
                    return;
                }
                save.setEnabled(false); cancel.setEnabled(false); scan.setEnabled(false); list.setEnabled(false);
                host.setEnabled(false); port.setEnabled(false); username.setEnabled(false); password.setEnabled(false); route.setEnabled(false); databases.setEnabled(false);
                dialog.setCancelable(false); dialog.setCanceledOnTouchOutside(false);
                status.setText("در حال آزمون دیتابیس و ذخیرهٔ محلی...");
                worker.execute(() -> {
                    boolean ok = false;
                    try {
                        ok = SqlConnectionConfig.testDatabase(h, p, db, u, secret);
                        if (ok && dialogActive.get() && !activity.isFinishing() && !activity.isDestroyed()) ok = SqlConnectionConfig.saveVerified(activity, h, p, db, u, secret, routeValue);
                        else ok = false;
                    } catch (Exception ignored1) { }
                    final boolean saved = ok;
                    activity.runOnUiThread(() -> {
                        if (activity.isFinishing() || activity.isDestroyed() || !dialog.isShowing()) return;
                        save.setEnabled(true); cancel.setEnabled(true); scan.setEnabled(true); list.setEnabled(true);
                        host.setEnabled(true); port.setEnabled(true); username.setEnabled(true); password.setEnabled(true); route.setEnabled(true); databases.setEnabled(true);
                        dialog.setCancelable(true); dialog.setCanceledOnTouchOutside(true);
                        if (!saved) {
                            status.setText("اتصال یا ذخیره انجام نشد. پورت را بررسی کنید؛ در صورت بسته بودن ۱۴۳۳، پورت فورواردشده را وارد و دوباره فهرست را دریافت کنید.");
                            return;
                        }
                        dialog.dismiss();
                        if (onSaved != null) onSaved.run();
                    });
                });
            });
        });
        scan.setOnClickListener(v -> {
            scan.setEnabled(false);
            status.setText("در حال جستجوی پورت‌های SQL در شبکهٔ محلی...");
            worker.execute(() -> {
                List<SqlConnectionConfig.ServerCandidate> found = SqlConnectionConfig.discoverLocalServers();
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || !dialog.isShowing()) return;
                    scan.setEnabled(true);
                    if (found.isEmpty()) {
                        status.setText("سروری روی ۱۴۳۳ یا ۵۰۵۰ در شبکهٔ محلی پیدا نشد؛ نام یا IP را دستی وارد کنید.");
                        return;
                    }
                    String[] labels = new String[found.size()];
                    for (int i = 0; i < found.size(); i++) {
                        SqlConnectionConfig.ServerCandidate candidate = found.get(i);
                        labels[i] = candidate.label + ":" + candidate.port;
                    }
                    new AlertDialog.Builder(activity, theme).setTitle("سرورهای پیدا‌شده")
                            .setItems(labels, (pick, which) -> {
                                SqlConnectionConfig.ServerCandidate candidate = found.get(which);
                                host.setText(candidate.host);
                                port.setText(String.valueOf(candidate.port));
                                route.setSelection(1);
                                status.setText("سرور انتخاب شد؛ اکنون فهرست دیتابیس‌ها را دریافت کنید.");
                            }).setNegativeButton("بستن", null).show();
                });
            });
        });
        list.setOnClickListener(v -> {
            String h = host.getText().toString().trim();
            int p = ConnectionSetupInputs.port(port.getText().toString());
            String u = username.getText().toString().trim();
            String secret = password.getText().toString();
            if (!SqlConnectionConfig.validHost(h) || !SqlConnectionConfig.validPort(p) || u.isEmpty() || secret.isEmpty()) {
                status.setText("نام یا IP سرور، نام کاربری و رمز را وارد کنید.");
                return;
            }
            final long requestVersion = inputVersion[0];
            list.setEnabled(false);
            status.setText("در حال آزمون TCP و دریافت فهرست دیتابیس‌ها...");
            worker.execute(() -> {
                List<String> result = new ArrayList<>();
                String error = "";
                try {
                    result = SqlConnectionConfig.listDatabases(h, p, u, secret).databases;
                    if (result.isEmpty()) error = "اتصال برقرار شد اما دیتابیسی برای نمایش در دسترس نیست.";
                } catch (Exception e) {
                    error = p == SqlConnectionConfig.DEFAULT_PORT
                            ? "پورت ۱۴۳۳ در دسترس نیست یا ورود SQL موفق نشد؛ اگر پورت دیگری به ۱۴۳۳ فوروارد شده، آن را وارد کنید."
                            : "اتصال روی پورت انتخاب‌شده برقرار نشد؛ آدرس، پورت و دسترسی مشاهدهٔ دیتابیس‌ها را بررسی کنید.";
                }
                final List<String> names = result;
                final String message = error;
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || !dialog.isShowing()) return;
                    list.setEnabled(true);
                    if (requestVersion != inputVersion[0]) {
                        status.setText("مشخصات اتصال تغییر کرد؛ فهرست دیتابیس‌ها را دوباره دریافت کنید.");
                        return;
                    }
                    loadedNames.clear();
                    dbNames.clear();
                    dbNames.add("— دیتابیس را انتخاب کنید —");
                    loadedNames.addAll(names);
                    dbNames.addAll(names);
                    dbAdapter.notifyDataSetChanged();
                    if (!SqlConnectionConfig.savedDatabase(activity).isEmpty()) {
                        int old = names.indexOf(SqlConnectionConfig.savedDatabase(activity));
                        if (old >= 0) databases.setSelection(old + 1);
                    }
                    status.setText(message.isEmpty()
                            ? "فهرست آماده است؛ دیتابیس موردنظر را انتخاب کنید."
                            : message);
                });
            });
        });
        dialog.show();
    }

    private static GradientDrawable shape(Activity activity, int color, int border, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(activity, radius));
        background.setStroke(dp(activity, 1), (border & 0x00ffffff) | 0x66000000);
        return background;
    }

    private static void addField(Activity a, LinearLayout form, String label, EditText edit,
                                 Typeface font, int textColor, int muted, int background, int accent, boolean ltr) {
        TextView caption = new TextView(a);
        caption.setText(label);
        caption.setTextSize(12);
        caption.setTypeface(font, Typeface.BOLD);
        caption.setTextColor(textColor);
        caption.setGravity(Gravity.RIGHT);
        form.addView(caption, lp());
        edit.setTextColor(textColor);
        edit.setHintTextColor(muted);
        edit.setTypeface(font);
        edit.setTextSize(14);
        edit.setMinHeight(dp(a, 48));
        edit.setPadding(dp(a, 13), dp(a, 8), dp(a, 13), dp(a, 8));
        edit.setBackground(shape(a, background, accent, 13));
        if (ltr) {
            edit.setTextDirection(View.TEXT_DIRECTION_LTR);
            edit.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        }
        form.addView(edit, lp());
    }

    private static void styleSpinner(Activity a, Spinner spinner, int background, int accent, int popup) {
        Drawable arrow = a.getDrawable(android.R.drawable.arrow_down_float).mutate();
        arrow.setTint(accent);
        LayerDrawable layer = new LayerDrawable(new Drawable[]{shape(a, background, accent, 13), arrow});
        layer.setLayerSize(1, dp(a, 18), dp(a, 18));
        layer.setLayerGravity(1, Gravity.LEFT | Gravity.CENTER_VERTICAL);
        layer.setLayerInsetLeft(1, dp(a, 12));
        spinner.setBackground(layer);
        spinner.setPopupBackgroundDrawable(shape(a, popup, accent, 10));
        spinner.setPadding(dp(a, 36), 0, dp(a, 12), 0);
        spinner.setMinimumHeight(dp(a, 48));
    }

    private static ArrayAdapter<String> themedAdapter(Activity a, List<String> items, Typeface font, int textColor, int surface) {
        return new ArrayAdapter<String>(a, android.R.layout.simple_spinner_item, items) {
            private View decorate(View view, boolean dropdown) {
                if (view instanceof TextView) {
                    TextView text = (TextView) view;
                    text.setTextColor(textColor);
                    text.setTypeface(font);
                    text.setTextSize(13);
                    text.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
                    text.setSingleLine(false);
                    text.setMinHeight(dp(a, 48));
                    if (dropdown) text.setBackgroundColor(surface);
                }
                return view;
            }
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                return decorate(super.getView(position, convertView, parent), false);
            }
            @Override public View getDropDownView(int position, View convertView, ViewGroup parent) {
                return decorate(super.getDropDownView(position, convertView, parent), true);
            }
        };
    }

    private static void styleAction(Activity a, Button button, Typeface font, int background, int textColor) {
        button.setAllCaps(false);
        button.setTypeface(font, Typeface.BOLD);
        button.setTextSize(13);
        button.setMinHeight(dp(a, 48));
        button.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled}, new int[]{}},
                new int[]{(textColor & 0x00ffffff) | 0x77000000, textColor}));
        button.setBackground(shape(a, background, background, 13));
    }

    private static EditText field(Activity activity, String hint, String value, int inputType) {
        EditText edit = new EditText(activity);
        edit.setHint(hint);
        edit.setSingleLine(true);
        edit.setInputType(inputType);
        if (value != null && !value.isEmpty()) edit.setText(value);
        return edit;
    }

    private static LinearLayout.LayoutParams lp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = 7;
        return p;
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
