package ir.meelano.android;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Set;

import static org.junit.Assert.assertEquals;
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

    @Test public void executiveDashboardFetchKeepsCoreSectionsAndReportsPartialFailures() throws Exception {
        try (Connection connection = openTestConnection()) {
            JSONObject dashboard = ManagerAnalytics.fetch(connection, 3);
            assertEquals(3, dashboard.optInt("range", -1));
            assertNotNull("Dashboard must include its latest-day sales/purchases block", dashboard.optJSONObject("today"));
            assertNotNull("Dashboard must include the selected-range sales block", dashboard.optJSONObject("sales"));
            assertNotNull("Dashboard must include a structured partial-error list", dashboard.optJSONArray("errors"));
            assertTrue("Dashboard freshness timestamp must be recorded after the query completes",
                    dashboard.optLong("syncAt", 0L) > 0L);
            assertFalse("The sample sales query should not be reported as a partial failure",
                    hasSectionError(dashboard.optJSONArray("errors"), "sales"));
            assertFalse("The sample purchase query should not be reported as a partial failure",
                    hasSectionError(dashboard.optJSONArray("errors"), "purchases"));
            JSONObject today = dashboard.optJSONObject("today");
            JSONObject latestSales = today == null ? null : today.optJSONObject("sales");
            assertNotNull("The latest-day sales block must be present", latestSales);
            assertTrue("The latest valid sale date must return its source row, not a silent zero",
                    latestSales.optLong("docs", 0L) > 0L);
            assertTrue("The selected trailing-year window must include the latest valid sale",
                    dashboard.optJSONObject("sales").optLong("docs", 0L) > 0L);
        }
    }

    @Test public void affectedReportsExecuteWithDetectedServerFunctionProfile() throws Exception {
        Connection raw = openTestConnection();
        String cacheKey = "manager-analytics-detected-" + System.nanoTime();
        boolean legacyFunctions = LegacySql.probe(raw, cacheKey);
        boolean trimLegacy = LegacySql.probeTrim(raw, cacheKey);
        try (Connection connection = LegacySql.wrap(raw, legacyFunctions, trimLegacy)) {
            runAffectedReports(connection);
        }
    }

    @Test public void affectedReportsExecuteWithSimulatedSqlServer2014FunctionProfile() throws Exception {
        Connection raw = openTestConnection();
        // TRY_CONVERT exists on SQL Server 2014 (compatibility level 110+); TRIM does not.
        // CI runs a SQL Server 2022 engine, so force only the missing-TRIM rewrite instead of
        // relying on server probes, which correctly report that the newer engine has TRIM.
        try (Connection connection = LegacySql.wrap(raw, false, true)) {
            try (Statement statement = connection.createStatement();
                 ResultSet result = statement.executeQuery("SELECT TRIM(N' x ')")) {
                assertTrue("TRIM compatibility rewrite should return a trimmed value", result.next());
                assertEquals("x", result.getString(1));
            }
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

    private static boolean hasSectionError(JSONArray errors, String section) {
        if (errors == null || section == null) return false;
        for (int i = 0; i < errors.length(); i++) {
            String message = errors.optString(i, "");
            if (message.startsWith(section + ":")) return true;
        }
        return false;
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
        JSONArray visitorGoals = ManagerAnalytics.visitorGoals(connection, 3);

        assertNotNull(visitorGoals);
        for (int i = 0; i < visitorGoals.length(); i++) {
            JSONObject visitor = visitorGoals.optJSONObject(i);
            assertNotNull("Visitor scorecard rows must carry an ID for vis_goals joins", visitor);
            assertFalse("Visitor scorecard rows must not join goals by display name", visitor.optString("id", "").isEmpty());
            assertEquals("Atiran has no vis_goals completion column; attainment must use sailfact sales",
                    visitor.optDouble("sales", 0), visitor.optDouble("achieved", 0), 0.01d);
        }
        assertNotNull(todaySales);
        assertNotNull(todayPurchases);
        assertNotNull(salesRange);
        assertNotNull(trend);
        assertTrue("The Jalali-dated sample should produce a real sales trend instead of a silent empty chart", trend.length() > 0);
        assertNotNull(aging);
        assertNotNull(debtorAging);
        assertFalse("Sample database should contain sales dates", "—".equals(todaySales.optString("date")));
        assertFalse("Sample database should contain purchase dates", "—".equals(todayPurchases.optString("date")));
        assertTrue("The latest active sales date must produce at least one sales row",
                todaySales.optLong("docs", 0L) > 0L);
        assertTrue("The latest active purchase date must produce at least one purchase row",
                todayPurchases.optLong("docs", 0L) > 0L);
        assertTrue("The latest sale must remain inside the selected seven-day range",
                salesRange.optLong("docs", 0L) > 0L);
    }
}
