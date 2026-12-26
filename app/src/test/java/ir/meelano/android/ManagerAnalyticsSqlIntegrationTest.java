package ir.meelano.android;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Set;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Optional real SQL Server syntax smoke tests; CI supplies the isolated Atiran sample DB. */
public class ManagerAnalyticsSqlIntegrationTest {
    private static final String URL_ENV = "MEELANO_SQL_TEST_URL";
    private static final String USER_ENV = "MEELANO_SQL_TEST_USER";
    private static final String PASSWORD_ENV = "MEELANO_SQL_TEST_PASSWORD";

    @Test public void affectedReportsExecuteOnSampleSqlServer() throws Exception {
        try (Connection connection = openTestConnection()) {
            runAffectedReports(connection);
        }
    }

    @Test public void affectedReportsExecuteWithSqlServer2014FunctionProfile() throws Exception {
        Connection raw = openTestConnection();
        String cacheKey = "manager-analytics-sql-2014-" + System.nanoTime();
        boolean legacyFunctions = LegacySql.probe(raw, cacheKey);
        boolean trimLegacy = LegacySql.probeTrim(raw, cacheKey);
        assertFalse("SQL Server 2014 supports TRY_CONVERT", legacyFunctions);
        assertTrue("SQL Server 2014 does not support TRIM", trimLegacy);
        try (Connection connection = LegacySql.wrap(raw, legacyFunctions, trimLegacy)) {
            runAffectedReports(connection);
        }
    }

    @Test public void affectedReportsExecuteAfterLegacySqlRewrite() throws Exception {
        Connection raw = openTestConnection();
        try (Connection connection = LegacySql.wrap(raw, true, true)) {
            runAffectedReports(connection);
        }
    }

    private static Connection openTestConnection() throws Exception {
        String url = System.getenv(URL_ENV);
        Assume.assumeTrue("SQL integration URL not configured", url != null && !url.trim().isEmpty());
        String user = System.getenv(USER_ENV);
        String password = System.getenv(PASSWORD_ENV);
        Class.forName("net.sourceforge.jtds.jdbc.Driver");
        return DriverManager.getConnection(url, user == null ? "" : user,
                password == null ? "" : password);
    }

    private static void runAffectedReports(Connection connection) throws Exception {
        ManagerAnalytics.clearMetadataCache();
        Set<String> columns = ManagerAnalytics.columns(connection, "sailfact");
        assertTrue("Atiran sample must exercise the Status soft-delete predicate",
                ManagerAnalytics.resolveFlexible(columns, "Status", "status") != null);

        JSONObject todaySales = ManagerAnalytics.rangeBlock(connection, true, 0);
        JSONObject todayPurchases = ManagerAnalytics.rangeBlock(connection, false, 0);
        JSONObject salesRange = ManagerAnalytics.rangeBlock(connection, true, 1);
        JSONArray trend = ManagerAnalytics.trend(connection, 7);
        JSONArray aging = ManagerAnalytics.collection(connection);
        JSONArray debtorAging = ManagerAnalytics.debtorAging(connection, 60);

        assertNotNull(todaySales);
        assertNotNull(todayPurchases);
        assertNotNull(salesRange);
        assertNotNull(trend);
        assertNotNull(aging);
        assertNotNull(debtorAging);
        assertFalse("Sample database should contain sales dates", "—".equals(todaySales.optString("date")));
        assertFalse("Sample database should contain purchase dates", "—".equals(todayPurchases.optString("date")));
    }
}
