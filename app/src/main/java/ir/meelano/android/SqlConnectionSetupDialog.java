package ir.meelano.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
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

/** First-run and recovery setup for the SQL Server's optional LAN and public/WAN endpoints. */
final class SqlConnectionSetupDialog {
    private SqlConnectionSetupDialog() { }

    private static final class Endpoint {
        final String kind;
        final String host;
        final int port;

        Endpoint(String kind, String host, int port) {
            this.kind = kind;
            this.host = host;
            this.port = port;
        }
    }

    static void show(Activity activity, Runnable onSaved) {
        if (activity == null || activity.isFinishing()) return;
        if (isUnifiedEdition(activity)) showDualAddressSetup(activity, onSaved);
        else showSingleAddressSetup(activity, onSaved);
    }

    private static boolean isUnifiedEdition(Activity activity) {
        try { return activity.getResources().getBoolean(R.bool.meelano_unified_edition); }
        catch (Exception ignored) { return false; }
    }

    private static void showDualAddressSetup(Activity activity, Runnable onSaved) {
        if (activity == null || activity.isFinishing()) return;
        SqlConnectionConfig.Endpoints saved = SqlConnectionConfig.endpoints(activity);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 18);
        form.setPadding(pad, pad, pad, dp(activity, 8));

        TextView intro = new TextView(activity);
        intro.setText("برای همان SQL Server می‌توانید هر دو نشانی را ثبت کنید: IP داخلی برای شبکهٔ محل کار و IP عمومی یا دامنه برای اینترنت بیرون از شبکه. برنامه با توجه به نوع شبکه، مسیر در دسترس را امتحان می‌کند. حداقل یک نشانی لازم است؛ پورت هر مسیر جداست و پیش‌فرض آن ۱۴۳۳ است. اگر مودم پورت خارجی دیگری را به ۱۴۳۳ فوروارد کرده، همان پورت خارجی را وارد کنید. رمز SQL با Android Keystore رمزگذاری می‌شود.");
        intro.setTextSize(13);
        intro.setGravity(Gravity.RIGHT);
        form.addView(intro, lp());

        addSection(form, "نشانی داخل شبکه (LAN)");
        EditText lanHost = field(activity, "IP داخلی یا نام سرور، مثال 192.168.1.20", saved.lanHost,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText lanPort = field(activity, "پورت SQL داخل شبکه (پیش‌فرض ۱۴۳۳)",
                String.valueOf(saved.lanPort), InputType.TYPE_CLASS_NUMBER);
        form.addView(lanHost, lp());
        form.addView(lanPort, lp());

        addSection(form, "نشانی اینترنتی (WAN)");
        EditText wanHost = field(activity, "IP عمومی یا دامنه، مثال sql.example.com", saved.wanHost,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText wanPort = field(activity, "پورت خارجی SQL (پیش‌فرض ۱۴۳۳)",
                String.valueOf(saved.wanPort), InputType.TYPE_CLASS_NUMBER);
        form.addView(wanHost, lp());
        form.addView(wanPort, lp());

        TextView routeLabel = new TextView(activity);
        routeLabel.setText("مسیر برای دریافت و آزمون فهرست دیتابیس‌ها");
        routeLabel.setTextSize(12);
        form.addView(routeLabel, lp());
        Spinner route = new Spinner(activity);
        ArrayAdapter<String> routes = new ArrayAdapter<>(activity,
                android.R.layout.simple_spinner_item,
                new String[]{"خودکار؛ داخلی سپس عمومی", "فقط نشانی داخل شبکه", "فقط نشانی عمومی"});
        routes.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        route.setAdapter(routes);
        form.addView(route, lp());

        EditText username = field(activity, "نام کاربری جایگزین SQL (اختیاری)", "",
                InputType.TYPE_CLASS_TEXT);
        EditText password = field(activity, "رمز جایگزین SQL (اختیاری؛ خالی = اعتبارنامهٔ امن)", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(username, lp());
        form.addView(password, lp());

        Spinner databases = new Spinner(activity);
        List<String> dbNames = new ArrayList<>();
        dbNames.add("— ابتدا دیتابیس‌های در دسترس را دریافت کنید —");
        ArrayAdapter<String> dbAdapter = new ArrayAdapter<>(activity,
                android.R.layout.simple_spinner_item, dbNames);
        dbAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        databases.setAdapter(dbAdapter);
        form.addView(databases, lp());

        TextView status = new TextView(activity);
        status.setTextSize(12);
        status.setGravity(Gravity.RIGHT);
        form.addView(status, lp());

        Button scan = new Button(activity);
        scan.setText("پیدا کردن سرورهای شبکهٔ محلی");
        form.addView(scan, lp());
        Button list = new Button(activity);
        list.setText("اتصال و دریافت فهرست دیتابیس‌ها");
        form.addView(list, lp());

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.addView(form);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("راه‌اندازی اتصال پایگاه داده")
                .setView(scroll)
                .setNegativeButton("بعداً", null)
                .setPositiveButton("آزمون و ذخیره", null)
                .create();
        ExecutorService worker = Executors.newSingleThreadExecutor();
        final List<String> loadedNames = new ArrayList<>();
        final Endpoint[] loadedEndpoint = new Endpoint[1];
        dialog.setOnDismissListener(ignored -> worker.shutdownNow());
        dialog.setOnShowListener(ignored -> {
            Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            save.setOnClickListener(v -> {
                int selection = databases.getSelectedItemPosition();
                if (loadedNames.isEmpty() || selection <= 0 || selection - 1 >= loadedNames.size()
                        || loadedEndpoint[0] == null) {
                    status.setText("ابتدا اتصال را بررسی و یک دیتابیس قابل‌دسترسی انتخاب کنید.");
                    return;
                }
                String lan = MeelanoServerEndpoint.cleanHost(lanHost.getText().toString());
                String lanPortText = MeelanoServerEndpoint.normalizeDigits(lanPort.getText().toString().trim());
                String wan = MeelanoServerEndpoint.cleanHost(wanHost.getText().toString());
                String wanPortText = MeelanoServerEndpoint.normalizeDigits(wanPort.getText().toString().trim());
                if (!validateEndpoints(lanHost, lanPort, wanHost, wanPort,
                        lan, lanPortText, wan, wanPortText, status)) return;

                Endpoint tested = loadedEndpoint[0];
                String currentHost = "lan".equals(tested.kind) ? lan : wan;
                int currentPort = SqlConnectionConfig.parsePort("lan".equals(tested.kind) ? lanPortText : wanPortText);
                if (!tested.host.equalsIgnoreCase(currentHost) || tested.port != currentPort) {
                    status.setText("نشانی یا پورت تغییر کرده است؛ فهرست دیتابیس‌ها را دوباره دریافت کنید.");
                    return;
                }
                String user = SqlConnectionConfig.effectiveUsername(activity, username.getText().toString());
                String secret = SqlConnectionConfig.effectivePassword(activity, password.getText().toString());
                if (user.isEmpty() || secret.isEmpty()) {
                    status.setText("اعتبارنامهٔ SQL امن در دسترس نیست؛ نام کاربری و رمز معتبر را وارد کنید.");
                    return;
                }
                String database = loadedNames.get(selection - 1);
                save.setEnabled(false);
                list.setEnabled(false);
                scan.setEnabled(false);
                status.setText("در حال بازبینی دسترسی دیتابیس، آزمون اتصال و ذخیرهٔ امن هر دو نشانی...");
                worker.execute(() -> {
                    boolean wasSaved = false;
                    String failure = "";
                    try {
                        List<String> latest = SqlConnectionConfig.listDatabases(
                                tested.host, tested.port, user, secret).databases;
                        boolean stillAccessible = false;
                        for (String candidate : latest) {
                            if (database.equalsIgnoreCase(candidate)) { stillAccessible = true; break; }
                        }
                        if (!stillAccessible) {
                            throw new IllegalArgumentException("دیتابیس انتخاب‌شده دیگر در فهرست قابل‌دسترسی نیست؛ فهرست را تازه کنید.");
                        }
                        if (!SqlConnectionConfig.testDatabase(tested.host, tested.port, database, user, secret)) {
                            throw new IllegalStateException("آزمون دیتابیس موفق نشد.");
                        }
                        wasSaved = SqlConnectionConfig.saveVerifiedPair(activity,
                                lan, lanPortText, wan, wanPortText, database, user, secret, tested.kind);
                        if (!wasSaved) {
                            failure = "اتصال موفق بود، اما رمزگذاری یا ذخیرهٔ امن تنظیمات انجام نشد. Android Keystore و فضای دستگاه را بررسی کنید.";
                        }
                    } catch (Exception e) {
                        failure = SqlConnectionConfig.setupFailureMessage(e, tested.port);
                    }
                    final boolean savedOk = wasSaved;
                    final String error = failure;
                    activity.runOnUiThread(() -> {
                        if (activity.isFinishing() || !dialog.isShowing()) return;
                        save.setEnabled(true);
                        list.setEnabled(true);
                        scan.setEnabled(true);
                        if (!savedOk) {
                            status.setText(error);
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
            list.setEnabled(false);
            status.setText("در حال جستجوی پورت‌های SQL در شبکهٔ محلی...");
            worker.execute(() -> {
                List<SqlConnectionConfig.ServerCandidate> found = SqlConnectionConfig.discoverLocalServers();
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || !dialog.isShowing()) return;
                    scan.setEnabled(true);
                    list.setEnabled(true);
                    if (found.isEmpty()) {
                        status.setText("سروری روی ۱۴۳۳ یا ۵۰۵۰ در شبکهٔ محلی پیدا نشد؛ IP داخلی را دستی وارد کنید.");
                        return;
                    }
                    String[] labels = new String[found.size()];
                    for (int i = 0; i < found.size(); i++) {
                        SqlConnectionConfig.ServerCandidate candidate = found.get(i);
                        labels[i] = candidate.label + ":" + candidate.port;
                    }
                    new AlertDialog.Builder(activity).setTitle("سرورهای پیدا‌شده")
                            .setItems(labels, (pick, which) -> {
                                SqlConnectionConfig.ServerCandidate candidate = found.get(which);
                                lanHost.setText(candidate.host);
                                lanPort.setText(String.valueOf(candidate.port));
                                route.setSelection(0);
                                status.setText("IP داخلی انتخاب شد؛ اکنون فهرست دیتابیس‌ها را دریافت کنید.");
                            }).setNegativeButton("بستن", null).show();
                });
            });
        });

        list.setOnClickListener(v -> {
            String lan = MeelanoServerEndpoint.cleanHost(lanHost.getText().toString());
            String lanPortText = MeelanoServerEndpoint.normalizeDigits(lanPort.getText().toString().trim());
            String wan = MeelanoServerEndpoint.cleanHost(wanHost.getText().toString());
            String wanPortText = MeelanoServerEndpoint.normalizeDigits(wanPort.getText().toString().trim());
            if (!validateEndpoints(lanHost, lanPort, wanHost, wanPort,
                    lan, lanPortText, wan, wanPortText, status)) return;

            List<Endpoint> attempts = endpointCandidates(lan, lanPortText, wan, wanPortText,
                    route.getSelectedItemPosition());
            if (attempts.isEmpty()) {
                status.setText(route.getSelectedItemPosition() == 1
                        ? "نشانی داخل شبکه را وارد کنید یا حالت خودکار را انتخاب کنید."
                        : "نشانی عمومی را وارد کنید یا حالت خودکار را انتخاب کنید.");
                return;
            }
            String user = SqlConnectionConfig.effectiveUsername(activity, username.getText().toString());
            String secret = SqlConnectionConfig.effectivePassword(activity, password.getText().toString());
            if (user.isEmpty() || secret.isEmpty()) {
                status.setText("اعتبارنامهٔ SQL امن در دسترس نیست؛ نام کاربری و رمز معتبر را وارد کنید.");
                return;
            }

            list.setEnabled(false);
            scan.setEnabled(false);
            loadedNames.clear();
            loadedEndpoint[0] = null;
            dbNames.clear();
            dbNames.add("— در حال آزمون نشانی‌ها و دریافت دیتابیس‌ها —");
            dbAdapter.notifyDataSetChanged();
            status.setText("در حال آزمون مسیرهای SQL و دریافت دیتابیس‌های قابل‌دسترسی...");
            worker.execute(() -> {
                List<String> result = new ArrayList<>();
                Endpoint successful = null;
                Exception lastError = null;
                boolean loggedInWithoutDatabase = false;
                for (Endpoint endpoint : attempts) {
                    try {
                        List<String> names = SqlConnectionConfig.listDatabases(
                                endpoint.host, endpoint.port, user, secret).databases;
                        if (!names.isEmpty()) {
                            result = names;
                            successful = endpoint;
                            break;
                        }
                        loggedInWithoutDatabase = true;
                        lastError = new IllegalStateException("ورود SQL انجام شد اما دیتابیس کاربری در دسترس پیدا نشد.");
                    } catch (Exception e) {
                        lastError = e;
                    }
                }
                final List<String> names = result;
                final Endpoint connected = successful;
                final String message = connected != null ? ""
                        : loggedInWithoutDatabase
                        ? "ورود SQL موفق بود، اما دیتابیس کاربریِ قابل‌دسترسی پیدا نشد. مجوز مشاهده و CONNECT دیتابیس‌ها را بررسی کنید."
                        : SqlConnectionConfig.setupFailureMessage(lastError,
                                lastError == null ? SqlConnectionConfig.DEFAULT_PORT : attempts.get(attempts.size() - 1).port);
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || !dialog.isShowing()) return;
                    list.setEnabled(true);
                    scan.setEnabled(true);
                    loadedNames.clear();
                    dbNames.clear();
                    dbNames.add("— دیتابیس را انتخاب کنید —");
                    loadedNames.addAll(names);
                    dbNames.addAll(names);
                    dbAdapter.notifyDataSetChanged();
                    if (connected != null) {
                        loadedEndpoint[0] = connected;
                        String savedDatabase = SqlConnectionConfig.savedDatabase(activity);
                        int old = names.indexOf(savedDatabase);
                        if (old >= 0) databases.setSelection(old + 1);
                        status.setText("فهرست از " + ("lan".equals(connected.kind) ? "IP داخلی" : "IP عمومی")
                                + " دریافت شد؛ دیتابیس موردنظر را انتخاب و ذخیره کنید. نشانی دیگر هم برای جابه‌جایی شبکه ذخیره می‌شود.");
                    } else {
                        status.setText(message);
                    }
                });
            });
        });
        dialog.show();
    }

    /** Legacy single-endpoint editor kept for specialist flavors; the LAN/WAN wizard is unified-only. */
    private static void showSingleAddressSetup(Activity activity, Runnable onSaved) {
        SqlConnectionConfig.Profile draft = SqlConnectionConfig.draft(activity);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 18);
        form.setPadding(pad, pad, pad, dp(activity, 8));

        TextView intro = new TextView(activity);
        intro.setText("نام یا IP سرور و پورت SQL را وارد کنید، دیتابیس‌های قابل‌دسترسی را دریافت و یکی را انتخاب کنید. پورت پیش‌فرض ۱۴۳۳ است؛ اگر مودم پورت خارجی دیگری را به ۱۴۳۳ فوروارد کرده، همان پورت را وارد کنید. رمز به‌صورت امن روی این دستگاه ذخیره می‌شود.");
        intro.setTextSize(13);
        intro.setGravity(Gravity.RIGHT);
        form.addView(intro, lp());

        EditText host = field(activity, "نام یا IP سرور", draft.host,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText port = field(activity, "پورت SQL (پیش‌فرض ۱۴۳۳)", String.valueOf(draft.port),
                InputType.TYPE_CLASS_NUMBER);
        EditText username = field(activity, "نام کاربری جایگزین SQL (اختیاری)", "", InputType.TYPE_CLASS_TEXT);
        EditText password = field(activity, "رمز جایگزین SQL (اختیاری؛ خالی = اعتبارنامهٔ امن)", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(host, lp());
        form.addView(port, lp());
        form.addView(username, lp());
        form.addView(password, lp());

        TextView routeLabel = new TextView(activity);
        routeLabel.setText("نوع آدرس");
        routeLabel.setTextSize(12);
        form.addView(routeLabel, lp());
        Spinner route = new Spinner(activity);
        ArrayAdapter<String> routeAdapter = new ArrayAdapter<>(activity,
                android.R.layout.simple_spinner_item,
                new String[]{"تشخیص خودکار", "سرور داخل شبکه", "IP عمومی / خارج شبکه"});
        routeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        route.setAdapter(routeAdapter);
        route.setSelection("wan".equals(draft.kind) ? 2 : 0);
        form.addView(route, lp());

        Spinner databases = new Spinner(activity);
        List<String> dbNames = new ArrayList<>();
        dbNames.add("— ابتدا فهرست دیتابیس‌ها را دریافت کنید —");
        ArrayAdapter<String> dbAdapter = new ArrayAdapter<>(activity,
                android.R.layout.simple_spinner_item, dbNames);
        dbAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        databases.setAdapter(dbAdapter);
        form.addView(databases, lp());

        TextView status = new TextView(activity);
        status.setTextSize(12);
        status.setGravity(Gravity.RIGHT);
        form.addView(status, lp());
        Button scan = new Button(activity);
        scan.setText("پیدا کردن سرورهای شبکهٔ محلی");
        form.addView(scan, lp());
        Button list = new Button(activity);
        list.setText("اتصال و نمایش دیتابیس‌ها");
        form.addView(list, lp());

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("تنظیم اتصال SQL Server")
                .setView(scroll)
                .setNegativeButton("انصراف", null)
                .setPositiveButton("آزمون و ذخیره", null)
                .create();
        ExecutorService worker = Executors.newSingleThreadExecutor();
        final List<String> loadedNames = new ArrayList<>();
        dialog.setOnDismissListener(ignored -> worker.shutdownNow());
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int selection = databases.getSelectedItemPosition();
            if (loadedNames.isEmpty() || selection <= 0 || selection - 1 >= loadedNames.size()) {
                status.setText("ابتدا فهرست را بگیرید و یک دیتابیس قابل‌دسترسی انتخاب کنید.");
                return;
            }
            String address = MeelanoServerEndpoint.cleanHost(host.getText().toString());
            String portText = MeelanoServerEndpoint.normalizeDigits(port.getText().toString().trim());
            if (!SqlConnectionConfig.validHost(address)) {
                host.setError("نام میزبان یا IP معتبر نیست."); host.requestFocus(); return;
            }
            if (!SqlConnectionConfig.validPortInput(portText)) {
                port.setError("پورت باید بین ۱ تا ۶۵۵۳۵ باشد."); port.requestFocus(); return;
            }
            int sqlPort = SqlConnectionConfig.parsePort(portText);
            String user = SqlConnectionConfig.effectiveUsername(activity, username.getText().toString());
            String secret = SqlConnectionConfig.effectivePassword(activity, password.getText().toString());
            if (user.isEmpty() || secret.isEmpty()) {
                status.setText("نام کاربری و رمز SQL معتبر وارد کنید."); return;
            }
            String database = loadedNames.get(selection - 1);
            String routeValue = route.getSelectedItemPosition() == 1 ? "lan"
                    : route.getSelectedItemPosition() == 2 ? "wan" : "auto";
            Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            save.setEnabled(false); list.setEnabled(false); scan.setEnabled(false);
            status.setText("در حال بازبینی دیتابیس و ذخیرهٔ امن تنظیمات...");
            worker.execute(() -> {
                boolean saved = false;
                String failure = "";
                try {
                    List<String> available = SqlConnectionConfig.listDatabases(address, sqlPort, user, secret).databases;
                    boolean found = false;
                    for (String candidate : available) if (database.equalsIgnoreCase(candidate)) { found = true; break; }
                    if (!found) throw new IllegalArgumentException("دیتابیس انتخاب‌شده دیگر در دسترس نیست؛ فهرست را تازه کنید.");
                    if (!SqlConnectionConfig.testDatabase(address, sqlPort, database, user, secret)) {
                        throw new IllegalStateException("آزمون دیتابیس موفق نشد.");
                    }
                    saved = SqlConnectionConfig.saveVerified(activity, address, sqlPort, database, user, secret, routeValue);
                    if (!saved) failure = "اتصال موفق بود اما ذخیرهٔ رمزگذاری‌شده انجام نشد؛ Android Keystore را بررسی کنید.";
                } catch (Exception e) {
                    failure = SqlConnectionConfig.setupFailureMessage(e, sqlPort);
                }
                final boolean savedOk = saved;
                final String message = failure;
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || !dialog.isShowing()) return;
                    save.setEnabled(true); list.setEnabled(true); scan.setEnabled(true);
                    if (!savedOk) { status.setText(message); return; }
                    dialog.dismiss();
                    if (onSaved != null) onSaved.run();
                });
            });
        }));
        scan.setOnClickListener(v -> {
            scan.setEnabled(false); list.setEnabled(false);
            status.setText("در حال جستجوی پورت‌های SQL در شبکهٔ محلی...");
            worker.execute(() -> {
                List<SqlConnectionConfig.ServerCandidate> found = SqlConnectionConfig.discoverLocalServers();
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || !dialog.isShowing()) return;
                    scan.setEnabled(true); list.setEnabled(true);
                    if (found.isEmpty()) {
                        status.setText("سروری روی ۱۴۳۳ یا ۵۰۵۰ پیدا نشد؛ نام یا IP را دستی وارد کنید.");
                        return;
                    }
                    String[] labels = new String[found.size()];
                    for (int i = 0; i < found.size(); i++) {
                        SqlConnectionConfig.ServerCandidate candidate = found.get(i);
                        labels[i] = candidate.label + ":" + candidate.port;
                    }
                    new AlertDialog.Builder(activity).setTitle("سرورهای پیدا‌شده")
                            .setItems(labels, (pick, which) -> {
                                SqlConnectionConfig.ServerCandidate candidate = found.get(which);
                                host.setText(candidate.host); port.setText(String.valueOf(candidate.port));
                                route.setSelection(1);
                                status.setText("سرور انتخاب شد؛ فهرست دیتابیس‌ها را دریافت کنید.");
                            }).setNegativeButton("بستن", null).show();
                });
            });
        });
        list.setOnClickListener(v -> {
            String address = MeelanoServerEndpoint.cleanHost(host.getText().toString());
            String portText = MeelanoServerEndpoint.normalizeDigits(port.getText().toString().trim());
            if (!SqlConnectionConfig.validHost(address)) { host.setError("نام میزبان یا IP معتبر نیست."); host.requestFocus(); return; }
            if (!SqlConnectionConfig.validPortInput(portText)) { port.setError("پورت معتبر نیست."); port.requestFocus(); return; }
            int sqlPort = SqlConnectionConfig.parsePort(portText);
            String user = SqlConnectionConfig.effectiveUsername(activity, username.getText().toString());
            String secret = SqlConnectionConfig.effectivePassword(activity, password.getText().toString());
            if (user.isEmpty() || secret.isEmpty()) { status.setText("نام کاربری و رمز SQL معتبر وارد کنید."); return; }
            list.setEnabled(false); scan.setEnabled(false);
            dbNames.clear(); dbNames.add("— در حال دریافت دیتابیس‌ها —"); dbAdapter.notifyDataSetChanged();
            status.setText("در حال آزمون TCP، ورود SQL و دریافت دیتابیس‌ها...");
            worker.execute(() -> {
                List<String> names = new ArrayList<>();
                String failure = "";
                try {
                    names = SqlConnectionConfig.listDatabases(address, sqlPort, user, secret).databases;
                    if (names.isEmpty()) failure = "ورود SQL موفق بود، اما دیتابیس قابل‌دسترسی پیدا نشد.";
                } catch (Exception e) { failure = SqlConnectionConfig.setupFailureMessage(e, sqlPort); }
                final List<String> result = names;
                final String message = failure;
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || !dialog.isShowing()) return;
                    list.setEnabled(true); scan.setEnabled(true);
                    loadedNames.clear(); loadedNames.addAll(result);
                    dbNames.clear(); dbNames.add("— دیتابیس را انتخاب کنید —"); dbNames.addAll(result);
                    dbAdapter.notifyDataSetChanged();
                    int old = result.indexOf(SqlConnectionConfig.savedDatabase(activity));
                    if (old >= 0) databases.setSelection(old + 1);
                    status.setText(message.isEmpty() ? "فهرست دیتابیس‌ها آماده است." : message);
                });
            });
        });
        dialog.show();
    }

    private static boolean validateEndpoints(EditText lanHostField, EditText lanPortField,
                                             EditText wanHostField, EditText wanPortField,
                                             String lanHost, String lanPort,
                                             String wanHost, String wanPort, TextView status) {
        if (lanHost.isEmpty() && wanHost.isEmpty()) {
            lanHostField.setError("حداقل IP داخلی یا عمومی را وارد کنید.");
            status.setText("برای اتصال، حداقل یک نشانی سرور لازم است.");
            return false;
        }
        if (!lanHost.isEmpty() && !SqlConnectionConfig.validHost(lanHost)) {
            lanHostField.setError("نام میزبان یا IP داخلی معتبر نیست.");
            lanHostField.requestFocus();
            return false;
        }
        if (!lanHost.isEmpty() && !SqlConnectionConfig.validPortInput(lanPort)) {
            lanPortField.setError("پورت داخلی باید بین ۱ تا ۶۵۵۳۵ باشد.");
            lanPortField.requestFocus();
            return false;
        }
        if (!wanHost.isEmpty() && !SqlConnectionConfig.validHost(wanHost)) {
            wanHostField.setError("IP عمومی یا دامنه معتبر نیست.");
            wanHostField.requestFocus();
            return false;
        }
        if (!wanHost.isEmpty() && !SqlConnectionConfig.validPortInput(wanPort)) {
            wanPortField.setError("پورت خارجی باید بین ۱ تا ۶۵۵۳۵ باشد.");
            wanPortField.requestFocus();
            return false;
        }
        if (!SqlConnectionConfig.validEndpointPair(lanHost, lanPort, wanHost, wanPort)) {
            status.setText("IP و پورت یکی از مسیرها معتبر نیست.");
            return false;
        }
        return true;
    }

    private static List<Endpoint> endpointCandidates(String lanHost, String lanPort,
                                                     String wanHost, String wanPort, int mode) {
        List<Endpoint> out = new ArrayList<>(2);
        if (mode != 2 && !lanHost.isEmpty()) {
            out.add(new Endpoint("lan", lanHost, SqlConnectionConfig.parsePort(lanPort)));
        }
        if (mode != 1 && !wanHost.isEmpty()) {
            out.add(new Endpoint("wan", wanHost, SqlConnectionConfig.parsePort(wanPort)));
        }
        return out;
    }

    private static void addSection(LinearLayout parent, String label) {
        TextView title = new TextView(parent.getContext());
        title.setText(label);
        title.setTextSize(14);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setGravity(Gravity.RIGHT);
        parent.addView(title, lp());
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
