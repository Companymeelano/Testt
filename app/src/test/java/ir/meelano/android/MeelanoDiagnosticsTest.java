package ir.meelano.android;

import org.junit.Test;

import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MeelanoDiagnosticsTest {
    @Test public void tableProbesAreReadOnlyAndCoverMajorDataAreas() {
        List<MeelanoDiagnostics.TableCheck> checks = MeelanoDiagnostics.tableChecks();
        assertEquals(72, checks.size());
        boolean sales = false, customers = false, attendance = false, delivery = false, chat = false, productionSchema = false;
        Set<String> ids = new HashSet<>();
        for (MeelanoDiagnostics.TableCheck check : checks) {
            String sql = check.statement().toUpperCase();
            assertTrue(sql.startsWith("SELECT TOP (0) * FROM ["));
            assertFalse(sql.contains("INSERT "));
            assertFalse(sql.contains("UPDATE "));
            assertFalse(sql.contains("DELETE "));
            assertFalse(sql.contains("EXEC "));
            assertFalse(sql.contains(";"));
            assertTrue("duplicate diagnostic id " + check.id(), ids.add(check.id()));
            if ("produce".equals(check.schema)) {
                productionSchema = true;
                assertTrue(sql.contains("[PRODUCE]."));
            }
            if (check.section.contains("فروش")) sales = true;
            if (check.section.contains("مشتریان")) customers = true;
            if (check.section.contains("حضور")) attendance = true;
            if (check.section.contains("تحویل")) delivery = true;
            if (check.section.contains("گفتگو")) chat = true;
        }
        assertTrue(sales);
        assertTrue(customers);
        assertTrue(attendance);
        assertTrue(delivery);
        assertTrue(chat);
        assertTrue(productionSchema);
    }

    @Test public void reportHasDetailedResultsButNeverCopiesRawJdbcMessage() {
        List<MeelanoDiagnostics.Result> results = new ArrayList<>();
        results.add(MeelanoDiagnostics.passed("sql.ok", "پایگاه داده", "SELECT 1", 17, "پاسخ دریافت شد."));
        SQLException secretBearing = new SQLException("password=needle-secret; server=private.internal", "42S02", 208);
        results.add(MeelanoDiagnostics.failed("sql.table", "فروش", "dbo.sailfact", MeelanoDiagnostics.FAIL, 82, secretBearing));

        String report = MeelanoDiagnostics.report("2026/12/19 10:20", "7.0.10", 36, "unified", results);
        assertTrue(report.contains("[PASS]"));
        assertTrue(report.contains("[FAIL]"));
        assertTrue(report.contains("82 ms"));
        assertTrue(report.contains("SQLState=42S02"));
        assertTrue(report.contains("کد=208"));
        assertFalse(report.contains("password=needle-secret"));
        assertFalse(report.contains("private.internal"));
        MainActivity.DbException wrapped = new MainActivity.DbException("connection refused: password=wrapped-secret; host=wrapped.internal");
        String safeWrapped = MeelanoDiagnostics.safeFailure(wrapped);
        assertTrue(safeWrapped.contains("TCP/SQL") || safeWrapped.contains("پیکربندی یا اتصال SQL"));
        assertFalse(safeWrapped.contains("wrapped-secret"));
        assertFalse(safeWrapped.contains("wrapped.internal"));
        MainActivity.DbException wrappedSql = new MainActivity.DbException(
                "SQL failure: account=private", new SQLException("server=private.internal; pwd=secret", "08001", 0));
        String safeCause = MeelanoDiagnostics.safeFailure(wrappedSql);
        assertTrue(safeCause.contains("SQLState=08001"));
        assertFalse(safeCause.contains("private.internal"));
        assertFalse(safeCause.contains("secret"));
        assertTrue(report.contains("نام میزبان/IP"));
    }

    @Test public void sqlTimeoutKeepsSafeStateAndCodeForCatalogFailureReport() {
        SQLTimeoutException timeout = new SQLTimeoutException(
                "password=not-for-report; server=private.internal", "HYT00", 0);

        String safe = MeelanoDiagnostics.safeFailure(timeout);

        assertTrue(safe.contains("مهلت پاسخ تمام شد"));
        assertTrue(safe.contains("SQLState=HYT00"));
        assertTrue(safe.contains("کد=0"));
        assertFalse(safe.contains("not-for-report"));
        assertFalse(safe.contains("private.internal"));
    }

    @Test public void vpnRouteWarningIsClearedWhenTheCurrentSqlPathIsVerified() {
        MeelanoDiagnostics.Result verifiedVpn = MeelanoDiagnostics.vpnRoutePolicy(true, false, true);
        assertEquals(MeelanoDiagnostics.PASS, verifiedVpn.status);
        assertTrue(verifiedVpn.detail.contains("مسیر فعلی SQL"));

        MeelanoDiagnostics.Result unverifiedVpn = MeelanoDiagnostics.vpnRoutePolicy(true, false, false);
        assertEquals(MeelanoDiagnostics.WARN, unverifiedVpn.status);

        MeelanoDiagnostics.Result directButUnverified = MeelanoDiagnostics.vpnRoutePolicy(true, true, false);
        assertEquals(MeelanoDiagnostics.WARN, directButUnverified.status);

        assertEquals(MeelanoDiagnostics.PASS, MeelanoDiagnostics.vpnRoutePolicy(false, false, false).status);
    }

    @Test public void missingObjectGuidanceSeparatesLazyAppTablesFromAtiranDependencies() {
        SQLException missingObject = new SQLException("private table information", "S0002", 208);
        assertTrue(MeelanoDiagnostics.isMissingSqlObject(missingObject));
        assertTrue(MeelanoDiagnostics.isMissingSqlObject(new SQLException("safe", "42S02", 0)));
        assertTrue(MeelanoDiagnostics.safeFailure(missingObject).contains("schema مورد انتظار"));
        assertEquals(MeelanoDiagnostics.MissingObjectKind.APPLICATION_OWNED_LAZY,
                MeelanoDiagnostics.missingObjectKind("sql.object.dbo.meelano_hr_staff"));
        assertEquals(MeelanoDiagnostics.MissingObjectKind.APPLICATION_OWNED_LAZY,
                MeelanoDiagnostics.missingObjectKind("sql.object.dbo.meelano_prefactors_ready_for_invoice"));
        assertEquals(MeelanoDiagnostics.MissingObjectKind.LEGACY_OR_OPTIONAL_ATIRAN,
                MeelanoDiagnostics.missingObjectKind("sql.object.dbo.Sys_Mandeh_Customer"));
        assertEquals(MeelanoDiagnostics.MissingObjectKind.ATIRAN_SCHEMA_REQUIRED,
                MeelanoDiagnostics.missingObjectKind("sql.object.dbo.variety"));
        assertEquals(MeelanoDiagnostics.MissingObjectKind.ATIRAN_SCHEMA_REQUIRED,
                MeelanoDiagnostics.missingObjectKind("sql.object.produce.formulation"));
        String[] featureDependencies = {"anbars", "inventory_anbars", "Inventory_Anbars_Variety",
                "ka_act", "buyfact", "subbuyfact", "overal_setting"};
        for (String table : featureDependencies) {
            String id = "sql.object.dbo." + table;
            assertEquals("wrong feature-dependency category for " + table,
                    MeelanoDiagnostics.MissingObjectKind.ATIRAN_FEATURE_DEPENDENCY,
                    MeelanoDiagnostics.missingObjectKind(id));
            assertTrue("feature probe should remain optional: " + table, find(table).optional);
            assertTrue("feature category should name the affected module: " + table,
                    MeelanoDiagnostics.missingObjectCategoryLabel(id).contains("ماژول انبار/تولید"));
            String guidance = MeelanoDiagnostics.objectMissingGuidance(id);
            assertTrue("guidance should be conditional on module use: " + table,
                    guidance.contains("اگر") || guidance.contains("در صورت"));
            assertTrue("guidance should direct schema checks to an administrator: " + table,
                    guidance.contains("مدیر پایگاه داده"));
        }
        assertEquals(MeelanoDiagnostics.MissingObjectKind.ATIRAN_SCHEMA_REQUIRED,
                MeelanoDiagnostics.missingObjectKind("sql.object.dbo.Quarter"));
        assertEquals(MeelanoDiagnostics.MissingObjectKind.LEGACY_OR_OPTIONAL_ATIRAN,
                MeelanoDiagnostics.missingObjectKind("sql.object.dbo.Visit"));
        assertEquals(MeelanoDiagnostics.MissingObjectKind.DATABASE_ADMIN_REVIEW,
                MeelanoDiagnostics.missingObjectKind("sql.object.dbo.inventory"));
        assertTrue(MeelanoDiagnostics.objectMissingGuidance("sql.object.dbo.meelano_hr_staff").contains("فقط‌خواندنی"));
        assertTrue(MeelanoDiagnostics.objectMissingGuidance("sql.object.dbo.variety").contains("schema رسمی آتیران"));
        assertTrue(MeelanoDiagnostics.objectMissingGuidance("sql.object.produce.formulation").contains("مدیر پایگاه داده"));
        assertTrue(MeelanoDiagnostics.objectMissingGuidance("sql.object.dbo.overal_setting").contains("id=67"));
        assertFalse(MeelanoDiagnostics.objectMissingGuidance("sql.object.dbo.variety").contains("private table information"));

        SQLException denied = new SQLException("server=private.internal; password=hidden", "42000", 229);
        assertTrue(MeelanoDiagnostics.isSqlObjectPermissionError(denied));
        assertFalse(MeelanoDiagnostics.isMissingSqlObject(denied));
    }

    @Test public void everyCatalogObjectHasSafeCategoryAndActionableGuidance() {
        for (MeelanoDiagnostics.TableCheck check : MeelanoDiagnostics.tableChecks()) {
            String id = check.id();
            assertFalse("missing category for " + id, MeelanoDiagnostics.missingObjectCategoryLabel(id).isEmpty());
            assertFalse("missing guidance for " + id, MeelanoDiagnostics.objectMissingGuidance(id).isEmpty());
            if (check.table.startsWith("meelano_")) {
                assertEquals(MeelanoDiagnostics.MissingObjectKind.APPLICATION_OWNED_LAZY,
                        MeelanoDiagnostics.missingObjectKind(id));
            }
            if ("produce".equals(check.schema)) {
                assertEquals(MeelanoDiagnostics.MissingObjectKind.ATIRAN_SCHEMA_REQUIRED,
                        MeelanoDiagnostics.missingObjectKind(id));
            }
        }
    }

    @Test public void optionalFailuresCanBeDistinguishedFromRequiredFailures() {
        MeelanoDiagnostics.TableCheck required = find("sailfact");
        MeelanoDiagnostics.TableCheck optional = find("meelano_chat_messages");
        MeelanoDiagnostics.TableCheck optionalProduction = find("Formulation");
        assertFalse(required.optional);
        assertTrue(optional.optional);
        assertTrue(optionalProduction.optional);
    }

    @Test public void intentionallyUnrunChecksRemainSkipped() {
        MeelanoDiagnostics.Result skipped = MeelanoDiagnostics.skipped(
                "external.ai", "دستیار هوشمند", "API هوش مصنوعی", "فراخوانی انجام نشد.");
        assertEquals(MeelanoDiagnostics.SKIP, skipped.status);
    }

    private MeelanoDiagnostics.TableCheck find(String table) {
        for (MeelanoDiagnostics.TableCheck check : MeelanoDiagnostics.tableChecks())
            if (table.equals(check.table)) return check;
        throw new AssertionError("missing diagnostic table " + table);
    }
}
