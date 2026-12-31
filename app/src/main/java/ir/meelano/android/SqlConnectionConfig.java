package ir.meelano.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Base64;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Direct SQL Server profile storage and connection policy for the main Android app.
 * Endpoints are stored as preferences and the selected SQL password is encrypted with an
 * app-specific Android Keystore AES-GCM key. Initial credential fallback is obtained from the
 * app's established default-configuration source; it is never repeated in this class or shown.
 */
final class SqlConnectionConfig {
    static final int DEFAULT_PORT = 1433;
    static final int FORWARDED_PORT = 5050;
    private static final String PREFS = MainActivity.PREFS_NAME;
    private static final String SECRET_KEY = "sql_password_keystore_v1";
    private static final String KEY_LAN_HOST = "sql_lan_host";
    private static final String KEY_WAN_HOST = "sql_wan_host";
    private static final String KEY_LAN_PORT = "sql_lan_port";
    private static final String KEY_WAN_PORT = "sql_wan_port";
    private static final String KEY_DB = "sql_database";
    private static final String KEY_USER = "sql_user";
    private static final String KEY_PASSWORD = "sql_password_ciphertext";
    private static final String KEY_LAST_ROUTE = "sql_last_route";
    private static final String KEY_STARTUP_SETUP_PROMPTED = "sql_startup_pair_setup_prompted_v1";
    private static final String KEY_STARTUP_SETUP_PENDING = "sql_startup_pair_setup_pending_v1";
    private static final String CIPHER_PREFIX = "g1:";

    private SqlConnectionConfig() { }

    static final class Profile {
        final String kind;
        final String host;
        final int port;
        final String database;
        final String user;
        final String password;

        Profile(String kind, String host, int port, String database, String user, String password) {
            this.kind = kind;
            this.host = host;
            this.port = port;
            this.database = database;
            this.user = user;
            this.password = password;
        }

        boolean complete() {
            return validHost(host) && validPort(port) && validDatabase(database)
                    && user != null && !user.trim().isEmpty()
                    && password != null && !password.isEmpty();
        }
    }

    /** The same SQL Server reached by its optional private-LAN and public/WAN addresses. */
    static final class Endpoints {
        final String lanHost;
        final int lanPort;
        final String wanHost;
        final int wanPort;

        Endpoints(String lanHost, int lanPort, String wanHost, int wanPort) {
            this.lanHost = lanHost == null ? "" : lanHost;
            this.lanPort = lanPort;
            this.wanHost = wanHost == null ? "" : wanHost;
            this.wanPort = wanPort;
        }
    }

    static List<Profile> candidates(Context context) {
        Context app = context.getApplicationContext();
        SharedPreferences p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String db = clean(p.getString(KEY_DB, ""));
        String user = clean(p.getString(KEY_USER, ""));
        String pass = readPassword(p);
        String lan = clean(p.getString(KEY_LAN_HOST, ""));
        String wan = clean(p.getString(KEY_WAN_HOST, ""));
        String lanPort = p.getString(KEY_LAN_PORT, "");
        String wanPort = p.getString(KEY_WAN_PORT, "");

        // Migrate the former single override endpoint without retaining compiled defaults.
        if (lan.isEmpty() && wan.isEmpty()) {
            String legacy = clean(p.getString("db_host_override", ""));
            if (legacy.isEmpty()) legacy = clean(p.getString("db_host", ""));
            if (!legacy.isEmpty()) {
                if (isPrivateAddress(legacy)) {
                    lan = legacy;
                    lanPort = p.getString("db_port_override", p.getString("db_port", ""));
                } else {
                    wan = legacy;
                    wanPort = p.getString("db_port_override", p.getString("db_port", ""));
                }
            }
        }
        if (db.isEmpty() || user.isEmpty() || pass.isEmpty()) return Collections.emptyList();

        List<Profile> out = new ArrayList<>(2);
        boolean lanFirst = preferLan(context, p.getString(KEY_LAST_ROUTE, ""));
        if (lanFirst) {
            add(out, "lan", lan, lanPort, db, user, pass);
            add(out, "wan", wan, wanPort, db, user, pass);
        } else {
            add(out, "wan", wan, wanPort, db, user, pass);
            add(out, "lan", lan, lanPort, db, user, pass);
        }
        return out;
    }

    /** True only when the saved credentials decrypt and at least one endpoint is complete/valid. */
    static boolean hasUsableProfile(Context context) {
        if (context == null) return false;
        try { return !candidates(context).isEmpty(); }
        catch (Exception ignored) { return false; }
    }

    static boolean shouldShowStartupSetupPrompt(boolean alreadyPrompted, boolean usableProfile) {
        return !alreadyPrompted && !usableProfile;
    }

    static boolean hasSavedProfile(Context context) {
        if (context == null) return false;
        try {
            SharedPreferences p = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            return !clean(p.getString(KEY_DB, "")).isEmpty();
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Current saved internal/external addresses, including migration of the former single host. */
    static Endpoints endpoints(Context context) {
        if (context == null) return new Endpoints("", DEFAULT_PORT, "", DEFAULT_PORT);
        Context app = context.getApplicationContext();
        SharedPreferences p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String lan = clean(p.getString(KEY_LAN_HOST, ""));
        String wan = clean(p.getString(KEY_WAN_HOST, ""));
        String lanPort = p.getString(KEY_LAN_PORT, "");
        String wanPort = p.getString(KEY_WAN_PORT, "");
        if (lan.isEmpty() && wan.isEmpty()) {
            String legacy = clean(p.getString("db_host_override", ""));
            if (legacy.isEmpty()) legacy = clean(p.getString("db_host", ""));
            String legacyPort = p.getString("db_port_override", p.getString("db_port", ""));
            if (!legacy.isEmpty()) {
                if (isPrivateAddress(legacy)) { lan = legacy; lanPort = legacyPort; }
                else { wan = legacy; wanPort = legacyPort; }
            }
        }
        return new Endpoints(lan, parsePort(lanPort), wan, parsePort(wanPort));
    }

    /** Show the dual-address onboarding only when no complete saved profile exists. */
    static boolean claimStartupSetupPrompt(Context context) {
        if (context == null) return false;
        try {
            Context app = context.getApplicationContext();
            SharedPreferences p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            boolean usableProfile = hasUsableProfile(app);
            boolean alreadyPrompted = p.getBoolean(KEY_STARTUP_SETUP_PROMPTED, false);
            if (!shouldShowStartupSetupPrompt(alreadyPrompted, usableProfile)) {
                if (usableProfile) {
                    // An older/deferred onboarding flag must not leave a stale setup shortcut
                    // after a usable profile has been migrated or restored.
                    p.edit().putBoolean(KEY_STARTUP_SETUP_PROMPTED, true)
                            .putBoolean(KEY_STARTUP_SETUP_PENDING, false).commit();
                }
                return false;
            }
            return p.edit().putBoolean(KEY_STARTUP_SETUP_PROMPTED, true)
                    .putBoolean(KEY_STARTUP_SETUP_PENDING, true).commit();
        } catch (Exception ignored) { return false; }
    }

    static boolean startupSetupPending(Context context) {
        if (context == null) return false;
        try {
            return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getBoolean(KEY_STARTUP_SETUP_PENDING, false);
        } catch (Exception ignored) { return false; }
    }

    private static void markStartupSetupComplete(SharedPreferences.Editor edit) {
        edit.putBoolean(KEY_STARTUP_SETUP_PROMPTED, true)
                .putBoolean(KEY_STARTUP_SETUP_PENDING, false);
    }

    static Profile selected(Context context) {
        List<Profile> all = candidates(context);
        return all.isEmpty() ? null : all.get(0);
    }

    static Profile draft(Context context) {
        Context app = context.getApplicationContext();
        SharedPreferences p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean lanFirst = preferLan(context, p.getString(KEY_LAST_ROUTE, ""));
        String host = lanFirst ? clean(p.getString(KEY_LAN_HOST, "")) : clean(p.getString(KEY_WAN_HOST, ""));
        String portText = lanFirst ? p.getString(KEY_LAN_PORT, "") : p.getString(KEY_WAN_PORT, "");
        if (host.isEmpty()) {
            host = lanFirst ? clean(p.getString(KEY_WAN_HOST, "")) : clean(p.getString(KEY_LAN_HOST, ""));
            portText = lanFirst ? p.getString(KEY_WAN_PORT, "") : p.getString(KEY_LAN_PORT, "");
        }
        if (host.isEmpty()) {
            host = clean(p.getString("db_host_override", p.getString("db_host", "")));
            portText = p.getString("db_port_override", p.getString("db_port", ""));
        }
        String route = isPrivateAddress(host) ? "lan" : "wan";
        return new Profile(route, host, parsePort(portText), clean(p.getString(KEY_DB, "")),
                clean(p.getString(KEY_USER, "")), readPassword(p));
    }

    /** Resolve a blank username through the existing application default, never by duplicating it here. */
    static String effectiveUsername(Context context, String entered) {
        String supplied = clean(entered);
        if (!supplied.isEmpty()) return supplied;
        try {
            SharedPreferences p = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String saved = clean(p.getString(KEY_USER, ""));
            if (!saved.isEmpty()) return saved;
        } catch (Exception ignored) { }
        String[] defaults = MainActivity.defaultDbConfig();
        return defaults != null && defaults.length > 3 ? clean(defaults[3]) : "";
    }

    /** A blank password uses the encrypted saved value, or the app's existing default on first setup. */
    static String effectivePassword(Context context, String entered) {
        if (entered != null && !entered.isEmpty()) return entered;
        try {
            SharedPreferences p = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String saved = readPassword(p);
            if (!saved.isEmpty()) return saved;
            // Do not silently fall back to a compiled default if a previously stored secret can no
            // longer be decrypted (for example after a device restore or Keystore reset).
            if (p.contains(KEY_PASSWORD)) return "";
        } catch (Exception ignored) { return ""; }
        String[] defaults = MainActivity.defaultDbConfig();
        return defaults != null && defaults.length > 4 ? defaults[4] : "";
    }

    static String savedDatabase(Context context) {
        return clean(context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_DB, ""));
    }

    static boolean testDatabase(String host, int port, String database, String user, String password)
            throws Exception {
        Profile candidate = new Profile(isPrivateAddress(host) ? "lan" : "wan", clean(host), port,
                clean(database), clean(user), password);
        try (java.sql.Connection ignored = connect(candidate, null)) {
            // connect() already proves that SQL can execute and that SQL Server opened this database.
            return true;
        }
    }

    private static void add(List<Profile> out, String kind, String host, String portText,
                            String db, String user, String pass) {
        if (host == null || host.isEmpty() || !validPortInput(portText)) return;
        Profile profile = new Profile(kind, host, parsePort(portText), db, user, pass);
        if (!profile.complete()) return;
        for (Profile existing : out) {
            if (existing.port == profile.port && existing.host.equalsIgnoreCase(profile.host)
                    && existing.database.equalsIgnoreCase(profile.database)) return;
        }
        out.add(profile);
    }

    private static boolean preferLan(Context context, String lastRoute) {
        String transport = activeTransport(context);
        if ("cell".equals(transport)) return false;
        if ("wifi".equals(transport) || "eth".equals(transport) || "vpn".equals(transport)) return true;
        return !"wan".equals(lastRoute);
    }

    private static String activeTransport(Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network network = cm == null ? null : cm.getActiveNetwork();
            NetworkCapabilities caps = network == null || cm == null ? null : cm.getNetworkCapabilities(network);
            if (caps == null) return "unknown";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "cell";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "wifi";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "eth";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return "vpn";
        } catch (Exception ignored) { }
        return "unknown";
    }

    static boolean saveVerified(Context context, String host, int port, String database,
                                String user, String password, String selectedRoute) {
        String cleanHost = clean(host);
        String cleanDb = clean(database);
        String cleanUser = clean(user);
        if (context == null || !validHost(cleanHost) || !validPort(port) || !validDatabase(cleanDb)
                || cleanUser.isEmpty() || password == null || password.isEmpty()) return false;

        Context app = context.getApplicationContext();
        SharedPreferences p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String route = "wan".equals(selectedRoute) ? "wan"
                : "lan".equals(selectedRoute) ? "lan"
                : (isPrivateAddress(cleanHost) ? "lan" : "wan");
        final String encryptedPassword;
        try { encryptedPassword = encryptPassword(password); }
        catch (Exception ignored) { return false; }

        // Commit the ciphertext and profile fields together so a failed preferences write cannot
        // leave new credentials attached to an old endpoint/database.
        SharedPreferences.Editor edit = p.edit()
                .putString(KEY_PASSWORD, encryptedPassword)
                .putString(KEY_DB, cleanDb)
                .putString(KEY_USER, cleanUser)
                .putString(KEY_LAST_ROUTE, route)
                .putString("db_host_override", "")
                .putString("db_port_override", "");
        markStartupSetupComplete(edit);
        if ("lan".equals(route)) {
            edit.putString(KEY_LAN_HOST, cleanHost).putString(KEY_LAN_PORT, String.valueOf(port));
        } else {
            edit.putString(KEY_WAN_HOST, cleanHost).putString(KEY_WAN_PORT, String.valueOf(port));
        }
        try { return edit.commit(); }
        catch (Exception ignored) { return false; }
    }

    /** Validate and save the LAN/WAN pair with one shared database and encrypted SQL secret. */
    static boolean saveVerifiedPair(Context context, String lanHostValue, String lanPortValue,
                                    String wanHostValue, String wanPortValue, String database,
                                    String user, String password, String verifiedRoute) {
        String lanHost = MeelanoServerEndpoint.cleanHost(lanHostValue);
        String wanHost = MeelanoServerEndpoint.cleanHost(wanHostValue);
        String lanPortText = MeelanoServerEndpoint.normalizeDigits(clean(lanPortValue));
        String wanPortText = MeelanoServerEndpoint.normalizeDigits(clean(wanPortValue));
        String cleanDb = clean(database);
        String cleanUser = clean(user);
        if (context == null || !validEndpointPair(lanHost, lanPortText, wanHost, wanPortText)
                || !validDatabase(cleanDb) || cleanUser.isEmpty() || password == null || password.isEmpty()) return false;

        int lanPort = lanHost.isEmpty() ? DEFAULT_PORT : parsePort(lanPortText);
        int wanPort = wanHost.isEmpty() ? DEFAULT_PORT : parsePort(wanPortText);
        String route = "wan".equals(verifiedRoute) && !wanHost.isEmpty() ? "wan"
                : "lan".equals(verifiedRoute) && !lanHost.isEmpty() ? "lan"
                : !lanHost.isEmpty() ? "lan" : "wan";
        Context app = context.getApplicationContext();
        SharedPreferences p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        final String encryptedPassword;
        try { encryptedPassword = encryptPassword(password); }
        catch (Exception ignored) { return false; }

        SharedPreferences.Editor edit = p.edit()
                .putString(KEY_LAN_HOST, lanHost)
                .putString(KEY_LAN_PORT, lanHost.isEmpty() ? "" : String.valueOf(lanPort))
                .putString(KEY_WAN_HOST, wanHost)
                .putString(KEY_WAN_PORT, wanHost.isEmpty() ? "" : String.valueOf(wanPort))
                .putString(KEY_DB, cleanDb)
                .putString(KEY_USER, cleanUser)
                .putString(KEY_PASSWORD, encryptedPassword)
                .putString(KEY_LAST_ROUTE, route)
                .remove("db_host_override")
                .remove("db_port_override");
        markStartupSetupComplete(edit);
        try { return edit.commit(); }
        catch (Exception ignored) { return false; }
    }

    /** An empty address is allowed; every supplied endpoint must be a valid host/port pair. */
    static boolean validEndpointPair(String lanHostValue, String lanPortValue,
                                     String wanHostValue, String wanPortValue) {
        String lanHost = MeelanoServerEndpoint.cleanHost(lanHostValue);
        String wanHost = MeelanoServerEndpoint.cleanHost(wanHostValue);
        if (lanHost.isEmpty() && wanHost.isEmpty()) return false;
        return (lanHost.isEmpty() || (validHost(lanHost) && validPortInput(lanPortValue)))
                && (wanHost.isEmpty() || (validHost(wanHost) && validPortInput(wanPortValue)));
    }

    static void rememberSuccessfulRoute(Context context, String route) {
        try {
            if ("lan".equals(route) || "wan".equals(route)) {
                context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putString(KEY_LAST_ROUTE, route).apply();
            }
        } catch (Exception ignored) { }
    }

    static ConnectionResult listDatabases(String host, int port, String user, String password)
            throws Exception {
        if (!validHost(host) || !validPort(port) || user == null || user.trim().isEmpty()
                || password == null || password.isEmpty()) throw new IllegalArgumentException("مشخصات اتصال کامل نیست.");
        probe(host, port, 3500);
        Class.forName("net.sourceforge.jtds.jdbc.Driver");
        String url = jdbcUrl(host, port, "master", "MEELANO-Setup");
        Properties props = properties(user, password);
        List<String> databases = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        try (java.sql.Connection c = java.sql.DriverManager.getConnection(url, props);
             java.sql.PreparedStatement ps = c.prepareStatement(
                     "SELECT name FROM sys.databases WHERE database_id > 4 AND state = 0 AND HAS_DBACCESS(name) = 1 ORDER BY name")) {
            ps.setQueryTimeout(12);
            try (java.sql.ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String name = rs.getString(1);
                    if (validDatabase(name) && seen.add(name.trim().toLowerCase(Locale.ROOT))) databases.add(name.trim());
                }
            }
        }
        return new ConnectionResult(databases);
    }

    static java.sql.Connection connect(Profile profile, String hostOverride) throws Exception {
        return connect(profile, hostOverride, "MEELANO-Android", 8, 45);
    }

    /** Shared verified connection path; caller-selected timeout keeps long-running tax reads intact. */
    static java.sql.Connection connect(Profile profile, String hostOverride, String appName,
                                       int loginTimeoutSeconds, int socketTimeoutSeconds) throws Exception {
        if (profile == null) throw new IllegalStateException("تنظیم اتصال SQL کامل نیست.");
        String host = hostOverride == null || hostOverride.trim().isEmpty() ? profile.host : hostOverride.trim();
        if (!validHost(host)) throw new IllegalArgumentException("نام یا IP سرور معتبر نیست.");
        if (!validPort(profile.port)) throw new IllegalArgumentException("پورت SQL معتبر نیست.");
        if (!validDatabase(profile.database)) throw new IllegalArgumentException("نام پایگاه داده SQL معتبر نیست.");
        if (profile.user == null || profile.user.trim().isEmpty() || profile.password == null || profile.password.isEmpty())
            throw new IllegalArgumentException("نام کاربری و رمز SQL کامل نیست.");
        if (appName == null || !appName.matches("[A-Za-z0-9_-]{1,40}")
                || loginTimeoutSeconds < 1 || loginTimeoutSeconds > 120
                || socketTimeoutSeconds < 1 || socketTimeoutSeconds > 600)
            throw new IllegalArgumentException("گزینه‌های اتصال SQL معتبر نیستند.");
        probe(host, profile.port, 3500);
        Class.forName("net.sourceforge.jtds.jdbc.Driver");
        java.sql.Connection connection = java.sql.DriverManager.getConnection(
                jdbcUrl(host, profile.port, profile.database, appName, loginTimeoutSeconds, socketTimeoutSeconds),
                properties(profile.user, profile.password));
        try {
            try (java.sql.Statement st = connection.createStatement()) {
                st.setQueryTimeout(8);
                try (java.sql.ResultSet rs = st.executeQuery("SELECT DB_NAME()")) {
                    if (!rs.next()) throw new IllegalStateException("SQL Server نام پایگاه دادهٔ انتخاب‌شده را برنگرداند.");
                    String actual = rs.getString(1);
                    if (actual == null || !actual.trim().equalsIgnoreCase(profile.database.trim()))
                        throw new IllegalStateException("SQL Server پایگاه دادهٔ انتخاب‌شده را باز نکرد.");
                }
            }
            // Detect the dialect on the actual database: SQL Server compatibility level can
            // differ between databases on the same host, so the cache key must include its name.
            return withLegacyCompatibility(connection, host, profile.port, profile.database);
        } catch (Exception e) {
            try { connection.close(); } catch (Exception ignored) { }
            throw e;
        }
    }

    /**
     * Apply the same SQL Server feature probes to every JDBC connection path, not only saved
     * profiles. In particular the legacy fallback path must rewrite TRY_* and TRIM queries too.
     */
    static java.sql.Connection withLegacyCompatibility(java.sql.Connection connection,
                                                        String host, int port, String database) {
        if (connection == null) throw new IllegalArgumentException("اتصال SQL تهی است.");
        String cacheKey = dialectCacheKey(host, port, database);
        try {
            return LegacySql.wrap(connection, LegacySql.probe(connection, cacheKey),
                    LegacySql.probeTrim(connection, cacheKey));
        } catch (RuntimeException e) {
            try { connection.close(); } catch (Exception ignored) { }
            throw e;
        }
    }

    /** SQL feature support is database/compatibility-level specific, not just host specific. */
    static String dialectCacheKey(String host, int port, String database) {
        return MeelanoServerEndpoint.socketHost(host).toLowerCase(Locale.ROOT) + ":" + port + "/"
                + clean(database).toLowerCase(Locale.ROOT);
    }

    private static String jdbcUrl(String host, int port, String database, String appName) {
        return jdbcUrl(host, port, database, appName, 8, 45);
    }

    private static String jdbcUrl(String host, int port, String database, String appName,
                                  int loginTimeoutSeconds, int socketTimeoutSeconds) {
        String jdbcHost = MeelanoServerEndpoint.jdbcHost(host);
        return "jdbc:jtds:sqlserver://" + jdbcHost + ":" + port + "/" + database
                + ";loginTimeout=" + loginTimeoutSeconds + ";socketTimeout=" + socketTimeoutSeconds
                + ";appName=" + appName + ";";
    }

    private static Properties properties(String user, String pass) {
        Properties p = new Properties();
        p.setProperty("user", user);
        p.setProperty("password", pass);
        p.setProperty("charset", "UTF-8");
        p.setProperty("sendStringParametersAsUnicode", "true");
        return p;
    }

    static void probe(String host, int port, int timeoutMs) throws Exception {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(MeelanoServerEndpoint.socketHost(host), port), Math.max(500, timeoutMs));
        } catch (Exception e) {
            if (port == DEFAULT_PORT) throw new Exception("پورت پیش‌فرض ۱۴۳۳ باز نیست؛ اگر مودم پورت جایگزین را به ۱۴۳۳ فوروارد کرده، آن پورت را وارد کنید.", e);
            throw new Exception("اتصال TCP به سرور و پورت انتخاب‌شده برقرار نشد؛ آدرس، پورت و فوروارد مودم را بررسی کنید.", e);
        }
    }

    static List<ServerCandidate> discoverLocalServers() {
        Set<String> networks = local24Networks();
        Set<String> hosts = new LinkedHashSet<>();
        for (String network : networks) for (int i = 1; i <= 254; i++) hosts.add(network + i);
        List<String> all = new ArrayList<>(hosts);
        if (all.isEmpty()) return Collections.emptyList();
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(32, all.size()));
        try {
            List<Callable<ServerCandidate>> jobs = new ArrayList<>();
            for (String host : all) jobs.add(() -> {
                for (int port : new int[]{DEFAULT_PORT, FORWARDED_PORT}) {
                    try (Socket socket = new Socket()) {
                        socket.connect(new InetSocketAddress(host, port), 350);
                        String name = host;
                        try {
                            String resolved = InetAddress.getByName(host).getCanonicalHostName();
                            if (resolved != null && !resolved.trim().isEmpty() && !resolved.equals(host))
                                name = resolved + " · " + host;
                        } catch (Exception ignored) { }
                        return new ServerCandidate(host, port, name);
                    } catch (Exception ignored) { }
                }
                return null;
            });
            List<Future<ServerCandidate>> futures = pool.invokeAll(jobs, 8, TimeUnit.SECONDS);
            List<ServerCandidate> out = new ArrayList<>();
            for (Future<ServerCandidate> future : futures) {
                if (!future.isDone() || future.isCancelled()) continue;
                try {
                    ServerCandidate candidate = future.get();
                    if (candidate != null) out.add(candidate);
                } catch (Exception ignored) { }
                if (out.size() >= 24) break;
            }
            return out;
        } catch (Exception ignored) {
            return Collections.emptyList();
        } finally {
            pool.shutdownNow();
        }
    }

    private static Set<String> local24Networks() {
        Set<String> out = new LinkedHashSet<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces == null) return out;
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                try {
                    if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
                    String name = ni.getName() == null ? "" : ni.getName().toLowerCase(Locale.ROOT);
                    if (!(name.startsWith("wlan") || name.startsWith("wl") || name.startsWith("eth")
                            || name.startsWith("en") || name.startsWith("ap"))) continue;
                    Enumeration<InetAddress> addresses = ni.getInetAddresses();
                    while (addresses.hasMoreElements()) {
                        InetAddress address = addresses.nextElement();
                        if (!(address instanceof Inet4Address) || !address.isSiteLocalAddress()) continue;
                        String ip = address.getHostAddress();
                        int dot = ip.lastIndexOf('.');
                        if (dot > 0) out.add(ip.substring(0, dot + 1));
                    }
                } catch (Exception ignored) { }
            }
        } catch (Exception ignored) { }
        return out;
    }

    static boolean isPrivateAddress(String host) {
        String value = MeelanoServerEndpoint.socketHost(clean(host));
        if (value.isEmpty()) return false;
        if (!value.contains(".") && !value.contains(":")) return true; // local Windows/SQL host name
        try {
            InetAddress address = InetAddress.getByName(value);
            return address.isSiteLocalAddress() || address.isLinkLocalAddress() || address.isLoopbackAddress();
        } catch (Exception ignored) {
            String lower = value.toLowerCase(Locale.ROOT);
            return lower.endsWith(".local") || lower.endsWith(".lan");
        }
    }

    static boolean validHost(String host) { return MeelanoServerEndpoint.validHost(host); }

    static boolean validDatabase(String database) {
        if (database == null) return false;
        String value = database.trim();
        if (value.isEmpty() || value.length() > 128 || value.contains(";")
                || value.contains("/") || value.contains("\\")) return false;
        for (int i = 0; i < value.length(); i++) if (Character.isISOControl(value.charAt(i))) return false;
        return true;
    }

    static boolean validPort(int port) { return port >= 1 && port <= 65535; }

    static boolean validPortInput(String raw) {
        String normalized = MeelanoServerEndpoint.normalizeDigits(raw == null ? "" : raw.trim());
        if (normalized.isEmpty()) return true; // blank is the standard SQL Server port, 1433
        if (!normalized.matches("[0-9]+")) return false;
        try { return validPort(Integer.parseInt(normalized)); }
        catch (NumberFormatException ignored) { return false; }
    }

    static int parsePort(String raw) {
        String normalized = MeelanoServerEndpoint.normalizeDigits(raw == null ? "" : raw.trim());
        if (normalized.isEmpty()) return DEFAULT_PORT;
        try {
            int port = Integer.parseInt(normalized);
            return validPort(port) ? port : DEFAULT_PORT;
        } catch (NumberFormatException ignored) {
            return DEFAULT_PORT;
        }
    }

    static String clean(String value) { return value == null ? "" : value.trim(); }

    private static String readPassword(SharedPreferences prefs) {
        String stored = prefs.getString(KEY_PASSWORD, "");
        if (stored.isEmpty() || !stored.startsWith(CIPHER_PREFIX)) return "";
        try {
            String[] parts = stored.substring(CIPHER_PREFIX.length()).split(":", 2);
            if (parts.length != 2) return "";
            byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP);
            byte[] ciphertext = Base64.decode(parts[1], Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, secretKey(false), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            return "";
        }
    }

    private static String encryptPassword(String password) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, secretKey(true));
        byte[] iv = cipher.getIV();
        byte[] encrypted = cipher.doFinal(password.getBytes(StandardCharsets.UTF_8));
        return CIPHER_PREFIX + Base64.encodeToString(iv, Base64.NO_WRAP) + ":"
                + Base64.encodeToString(encrypted, Base64.NO_WRAP);
    }

    /** Safe, actionable setup text; driver messages and credential-bearing details are never surfaced. */
    static String setupFailureMessage(Throwable error, int port) {
        boolean network = false;
        boolean authentication = false;
        boolean database = false;
        boolean storage = false;
        for (Throwable t = error; t != null; t = t.getCause()) {
            String message = t.getMessage() == null ? "" : t.getMessage().toLowerCase(Locale.ROOT);
            if (t instanceof java.net.UnknownHostException || t instanceof java.net.ConnectException
                    || t instanceof java.net.SocketTimeoutException || t instanceof java.net.NoRouteToHostException
                    || message.contains("connection refused") || message.contains("timed out")
                    || message.contains("network is unreachable") || message.contains("tcp")) network = true;
            if (message.contains("login failed") || message.contains("login failure")
                    || message.contains("authentication") || message.contains("28000")
                    || message.contains("password")) authentication = true;
            if (message.contains("cannot open database") || message.contains("database access")
                    || message.contains("4060") || message.contains("has_dbaccess")
                    || message.contains("permission denied")
                    || (message.contains("permission") && (message.contains("denied") || message.contains("not allowed")))
                    || message.contains("view any database") || message.contains("دیتابیس انتخاب‌شده")
                    || message.contains("پایگاه دادهٔ انتخاب‌شده")) database = true;
            if (message.contains("keystore") || message.contains("storage")
                    || message.contains("ذخیره")) storage = true;
            if (t instanceof java.sql.SQLException) {
                java.sql.SQLException sql = (java.sql.SQLException) t;
                if ("28000".equals(sql.getSQLState())) authentication = true;
                if (sql.getErrorCode() == 4060) database = true;
            }
        }
        if (storage) return "اتصال آزموده شد، اما رمزگذاری یا ذخیرهٔ امن تنظیمات انجام نشد. فضای دستگاه و Android Keystore را بررسی کنید.";
        if (authentication) return "سرور پاسخ داد اما ورود SQL رد شد؛ نام کاربری، رمز پیش‌فرض برنامه یا مجوز حساب را بررسی کنید. رمز نمایش داده نمی‌شود.";
        if (database) return "ورود SQL انجام شد، اما دیتابیس انتخاب‌شده قابل بازشدن نیست؛ دسترسی CONNECT و نام دیتابیس را بررسی کنید.";
        if (network) {
            if (port == DEFAULT_PORT) return "به سرور روی پورت ۱۴۳۳ دسترسی نیست؛ آدرس، فایروال و سرویس SQL Server را بررسی کنید. اگر مودم پورت دیگری را به ۱۴۳۳ فوروارد کرده، همان پورت خارجی را وارد کنید.";
            return "به سرور روی پورت واردشده دسترسی نیست؛ آدرس، فایروال و فوروارد پورت خارجی به ۱۴۳۳ را بررسی کنید.";
        }
        String own = error == null ? "" : error.getMessage();
        if (own != null && (own.contains("نام یا IP") || own.contains("پورت باید")
                || own.contains("مشخصات اتصال") || own.contains("پایگاه دادهٔ انتخاب‌شده")
                || own.contains("دیتابیس انتخاب‌شده"))) return own;
        return "اتصال یا بررسی دسترسی SQL کامل نشد. آدرس، دسترسی کاربر و دیتابیس انتخاب‌شده را بررسی کنید؛ جزئیات حساس نمایش داده نمی‌شود.";
    }

    private static SecretKey secretKey(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(SECRET_KEY)) return (SecretKey) store.getKey(SECRET_KEY, null);
        if (!create) throw new IllegalStateException("SQL credential key is unavailable");
        KeyGenerator generator = KeyGenerator.getInstance(
                android.security.keystore.KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new android.security.keystore.KeyGenParameterSpec.Builder(SECRET_KEY,
                android.security.keystore.KeyProperties.PURPOSE_ENCRYPT
                        | android.security.keystore.KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return generator.generateKey();
    }

    static final class ServerCandidate {
        final String host;
        final int port;
        final String label;
        ServerCandidate(String host, int port, String label) {
            this.host = host;
            this.port = port;
            this.label = label;
        }
    }

    static final class ConnectionResult {
        final List<String> databases;
        ConnectionResult(List<String> databases) { this.databases = databases; }
    }
}
