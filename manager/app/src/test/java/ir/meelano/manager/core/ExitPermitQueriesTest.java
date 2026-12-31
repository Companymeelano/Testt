package ir.meelano.manager.core;

import ir.meelano.manager.data.Meta;
import org.junit.Test;

import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ExitPermitQueriesTest {
    private Meta sampleMeta() throws Exception {
        return new Meta(ReportCatalogIntegrityTest.connection(ReportCatalogIntegrityTest.loadManifest()));
    }

    @Test
    public void dailyQueryUsesBusinessDateAndRanksBeforeCurrentInvoiceFlags() throws Exception {
        Queries.Q q = ExitPermitQueries.permitsOn(sampleMeta(), "1405/07/14");
        String sql = q.sql.toLowerCase(Locale.US);

        assertEquals(1, q.binds.size());
        assertEquals("1405/07/14", q.binds.get(0));
        assertTrue(sql.contains("[date__]"));
        assertTrue("permit rows are reduced to one row per unique sh_taraz",
                sql.contains("group by try_convert(bigint,p.[sh_taraz])"));
        assertTrue(sql.contains("row_number() over (partition by try_convert(bigint,s.[shfacfo])"));
        assertTrue(sql.contains("order by try_convert(bigint,s.[rdf__]) desc"));
        assertTrue(sql.contains("where r.[__current_rank]=1"));
        assertTrue(sql.contains("r.[active]"));
        assertTrue(sql.contains("r.[deleted]"));
        assertTrue(sql.indexOf("where r.[__current_rank]=1") < sql.indexOf("r.[active]"));
        assertTrue(sql.contains("left join invoicetotals"));
        assertTrue(sql.contains("try_convert(decimal(19,4),h.[all]) as [allamount]"));
        assertTrue(sql.contains("try_convert(decimal(19,4),h.[all_fel]) as [allfelamount]"));
        assertTrue(sql.contains("sum(e.[allamount])"));
        assertTrue(sql.contains("sum(e.[allfelamount])"));
        assertTrue(sql.contains("[allmissingcount]"));
        assertTrue(sql.contains("[allfelmissingcount]"));
        assertTrue(sql.contains("[amountreviewcount]"));
        assertTrue(sql.contains("group by try_convert(bigint,d.[shfacfo])"));
        assertTrue("delivery rows are grouped before they can join to invoice money",
                sql.contains("deliveryevidence as (select try_convert(bigint,d.[shfacfo]) as [invoiceno]"));
        assertTrue(sql.contains("deliveryconflictcount"));
        assertTrue(sql.contains("exceptioninvoicecount"));
        assertFalse("the summary leaves a missing amount NULL instead of inventing zero",
                sql.contains("coalesce(t.[alltotal],cast(0 as decimal"));
        assertTrue(sql.contains("for xml path('')"));
        assertFalse("draft permits are excluded by querying taraz, not taraz_pish", sql.contains("taraz_pish"));
        assertFalse("draft invoice prefactors are excluded by querying sailfact, not sailfact_pish", sql.contains("sailfact_pish"));
    }

    @Test
    public void invoiceDrilldownKeepsAssignedVisitorAndConfirmedDeliverySeparate() throws Exception {
        Queries.Q q = ExitPermitQueries.invoicesForPermit(sampleMeta(), 314L);
        String sql = q.sql.toLowerCase(Locale.US);

        assertEquals(1, q.binds.size());
        assertEquals(314L, q.binds.get(0));
        assertTrue(sql.contains("h.[vis_rdf]"));
        assertTrue(sql.contains("rdfmamorpakhsh"));
        assertTrue("distributor name lookup is limited to Atiran distributor-kind rows",
                sql.contains("try_convert(int,vd.[kind])=3"));
        assertTrue(sql.contains("ثبت‌نشده در منبع تأیید تحویل"));
        assertTrue(sql.contains("sailfact"));
        assertTrue(sql.contains("taeediehersalfactor"));
        assertTrue(sql.contains("[all]"));
        assertTrue(sql.contains("[all_fel]"));
        assertTrue(sql.contains("invoiceStatusRaw".toLowerCase(Locale.US)));
        assertTrue(sql.contains("taaraz.mamorp_rdf") || sql.contains("taraz.mamorp_rdf"));
        assertTrue(sql.contains("distributorcomparisoncode"));
        assertFalse("Status is exposed as raw source data, never interpreted as accounting approval",
                sql.contains("status=1") || sql.contains("فاکتور تأیید شده"));
        assertFalse("a visit event is not an invoice link", sql.contains("hamrah.visit"));
    }

    @Test
    public void reportIsDailyAndExposesReconciliationColumns() {
        ReportCatalog.Spec spec = ReportCatalog.byId("exit_permit_daily");
        assertTrue(spec != null);
        assertFalse(spec.needsRange);
        assertTrue(hasColumn(spec, "permitDataConflict"));
        assertTrue(hasColumn(spec, "invoiceCount"));
        assertTrue(hasColumn(spec, "invoiceNumbers"));
        assertTrue(hasColumn(spec, "allTotal"));
        assertTrue(hasColumn(spec, "allMissingCount"));
        assertTrue(hasColumn(spec, "allFelTotal"));
        assertTrue(hasColumn(spec, "allFelMissingCount"));
        assertTrue(hasColumn(spec, "amountReviewCount"));
        assertTrue(hasColumn(spec, "deliveryConfirmedCount"));
        assertTrue(hasColumn(spec, "deliveryUnregisteredCount"));
        assertTrue(hasColumn(spec, "deliveryUnknownCount"));
        assertTrue(hasColumn(spec, "deliveryConflictCount"));
        assertTrue(hasColumn(spec, "distributorMismatchCount"));
        assertTrue(hasColumn(spec, "distributorUnknownCount"));
        assertTrue(hasColumn(spec, "visitorMissingCount"));
        assertTrue(hasColumn(spec, "statusMissingCount"));
        assertTrue(hasColumn(spec, "permitDataConflictCount"));
        assertTrue(hasColumn(spec, "exceptionInvoiceCount"));
    }

    private static boolean hasColumn(ReportCatalog.Spec spec, String key) {
        for (ReportCatalog.Col col : spec.cols) if (key.equals(col.key)) return true;
        return false;
    }
}
