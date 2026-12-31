package ir.meelano.android;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class ManagerAnalyticsSqlTest {
    @Test public void latestDateQueryExcludesInactiveAndSoftDeletedFactors() {
        Set<String> columns = new HashSet<>(Arrays.asList("date", "active", "Deleted", "Status"));
        String sql = ManagerAnalytics.latestDateSql("sailfact", "date", columns);

        assertTrue(sql.contains("MAX(NULLIF(CONVERT(nvarchar(20),[date]),N''))"));
        assertTrue(sql.contains("WHERE 1=1 AND (UPPER(LTRIM(RTRIM(TRY_CONVERT(nvarchar(20),[active]))))"));
        assertTrue(sql.contains("TRY_CONVERT(nvarchar(40),[Deleted])"));
        assertTrue(sql.contains("[Status]"));
    }

    @Test public void jalaliRangesUseCanonicalCalendarBoundariesInsteadOfGregorianSqlDateParsing() {
        String day = ManagerAnalytics.rangeCondition(Collections.emptySet(), "date", "1405/07/14", 0, "x");
        String week = ManagerAnalytics.rangeCondition(Collections.emptySet(), "date", "1405/07/14", 1, "x");
        String month = ManagerAnalytics.rangeCondition(Collections.emptySet(), "date", "1405/07/14", 2, "x");
        String year = ManagerAnalytics.rangeCondition(Collections.emptySet(), "date", "1405/07/14", 3, "x");

        assertTrue(day.endsWith("=N'1405/07/14'"));
        assertTrue(week.contains(">=N'1405/07/08'"));
        assertTrue(week.contains("<=N'1405/07/14'"));
        assertTrue(month.contains(">=N'1405/06/14'"));
        assertTrue(year.contains(">=N'1404/07/14'"));
        assertTrue("The field's Jalali text must be trimmed and compared as text", week.contains("LEFT(LTRIM(RTRIM(TRY_CONVERT(nvarchar(30),x.[date]))),10)"));
        assertFalse("Jalali date columns cannot be converted to Gregorian SQL dates", week.contains("TRY_CONVERT(date"));
    }

    @Test public void twelveMonthComparisonUsesJalaliPreviousTwelveMonthBoundaries() {
        String previous = ManagerAnalytics.previousRangeCondition("date", "1405/09/15", 3);

        assertTrue(previous.contains(">=N'1403/09/15'"));
        assertTrue(previous.contains("<N'1404/09/15'"));
        assertFalse("The Jalali comparison should not pass its dates to Gregorian DATEADD", previous.contains("DATEADD(month"));
    }

    @Test public void previousComparisonUsesSameDurationForEachSupportedRange() {
        assertTrue(ManagerAnalytics.previousRangeCondition("date", "1405/09/15", 0).contains(">=N'1405/09/14'"));
        assertTrue(ManagerAnalytics.previousRangeCondition("date", "1405/09/15", 1).contains(">=N'1405/09/02'"));
        assertTrue(ManagerAnalytics.previousRangeCondition("date", "1405/09/15", 1).contains("<N'1405/09/09'"));
        assertTrue(ManagerAnalytics.previousRangeCondition("date", "1405/09/15", 2).contains(">=N'1405/07/15'"));
        assertTrue(ManagerAnalytics.previousRangeCondition("date", "1405/09/15", 2).contains("<N'1405/08/15'"));
        assertTrue(ManagerAnalytics.previousRangeCondition("date", "2026-12-26", 1).contains("DATEADD(day,-13,"));
        assertEquals(2, ManagerAnalytics.normalizeRange(99));
        assertEquals(2, ManagerAnalytics.normalizeRange(-1));
        assertEquals(3, ManagerAnalytics.normalizeRange(3));
    }

    @Test public void partialFetchErrorsAreNotMistakenForACompleteDashboard() throws Exception {
        JSONObject result = new JSONObject().put("errors", new JSONArray());
        assertFalse(ManagerAnalytics.hasFetchErrors(result));
        result.put("errors", new JSONArray().put("sales: timeout"));
        assertTrue(ManagerAnalytics.hasFetchErrors(result));
        assertFalse(ManagerAnalytics.hasFetchErrors(new JSONObject()));
    }

    @Test public void aClosedConnectionProducesAVisibleErrorForEachSkippedDashboardSection() throws Exception {
        Connection closed = (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
                (proxy, method, args) -> {
                    if ("isClosed".equals(method.getName())) return true;
                    if ("toString".equals(method.getName())) return "closed-test-connection";
                    Class<?> result = method.getReturnType();
                    if (result == boolean.class) return false;
                    if (result == int.class) return 0;
                    if (result == long.class) return 0L;
                    return null;
                });

        JSONObject dashboard = ManagerAnalytics.fetch(closed, 2);
        JSONArray errors = dashboard.optJSONArray("errors");
        assertNotNull(errors);
        assertTrue("All skipped reports must be identifiable rather than silently omitted", errors.length() >= 15);
        assertTrue(errors.optString(0, "").startsWith("today.sales:"));
        assertTrue(errors.optString(1, "").startsWith("today.purchases:"));
        assertTrue(ManagerAnalytics.hasFetchErrors(dashboard));
        assertTrue(dashboard.optLong("syncAt", 0L) > 0L);
    }

    @Test public void atiranVisitorGoalsResolveRealKeysAndExcludeDimensionScopedTargets() {
        Set<String> visitorColumns = new HashSet<>(Arrays.asList("vis_rdf", "vis_name"));
        Set<String> goalColumns = new HashSet<>(Arrays.asList("rdf", "baze_rdf", "vis_rdf", "CustomerGroupRdf",
                "mab", "ted", "Active", "KalaGroupRdf", "InventoryID", "ProvinceID", "CityID", "RegionID",
                "PathID", "SysID", "QuarterID"));

        assertEquals("vis_rdf", ManagerAnalytics.visitorKeyColumn(visitorColumns));
        assertEquals("vis_rdf", ManagerAnalytics.resolveFlexible(goalColumns, "vis_rdf", "visitor", "visitor_rdf"));
        assertEquals("baze_rdf", ManagerAnalytics.resolveFlexible(goalColumns, "baze_rdf"));
        assertEquals("mab", ManagerAnalytics.resolveFlexible(goalColumns, "mab", "target", "amount"));

        String generic = ManagerAnalytics.genericVisitorGoalPredicate(goalColumns, "g");
        for (String dimension : Arrays.asList("CustomerGroupRdf", "KalaGroupRdf", "InventoryID", "ProvinceID",
                "CityID", "RegionID", "PathID", "SysID", "QuarterID")) {
            assertTrue("Generic goals must ignore nonzero scoped dimension " + dimension,
                    generic.contains("g.[" + dimension + "] IS NULL")
                            && generic.contains("TRY_CONVERT(decimal(19,0),g.[" + dimension + "])=0"));
        }
        assertBalanced(generic);
    }

    @Test public void softDeleteStatusPredicateHasBalancedParentheses() {
        Set<String> columns = new HashSet<>(Arrays.asList("Status"));
        String condition = ManagerAnalytics.softDeleteCondition(columns, "x");

        assertFalse(condition.isEmpty());
        assertBalanced(condition);
    }

    @Test public void softDeleteStatusAndFlagsPredicatesHaveBalancedParentheses() {
        Set<String> columns = new HashSet<>(Arrays.asList("Deleted", "Status", "Cancel"));
        String condition = ManagerAnalytics.softDeleteCondition(columns, "x");

        assertFalse(condition.isEmpty());
        assertBalanced(condition);
    }

    private static void assertBalanced(String sql) {
        int depth = 0;
        boolean quoted = false;
        for (int i = 0; i < sql.length(); i++) {
            char ch = sql.charAt(i);
            if (ch == '\'') {
                if (quoted && i + 1 < sql.length() && sql.charAt(i + 1) == '\'') {
                    i++;
                    continue;
                }
                quoted = !quoted;
                continue;
            }
            if (quoted) continue;
            if (ch == '(') depth++;
            else if (ch == ')') {
                depth--;
                if (depth < 0) throw new AssertionError("Unexpected closing parenthesis in: " + sql);
            }
        }
        assertFalse("Unterminated SQL string literal: " + sql, quoted);
        assertEquals("Unbalanced SQL predicate: " + sql, 0, depth);
    }
}
