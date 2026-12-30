package ir.meelano.manager.core;

import ir.meelano.manager.data.Meta;

import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Read-only queries for the manager's daily exit-permit reconciliation report. */
public final class ExitPermitQueries {
    private ExitPermitQueries() { }

    private static final class Fields {
        final String permitTable;
        final String permitId;
        final String permitDate;
        final String vehicleName;
        final String driverName;
        final String driverId;
        final String plannedDistributorName;
        final String plannedDistributorId;
        final String invoiceTable;
        final String invoiceNo;
        final String invoiceVersion;
        final String invoicePermit;
        final String invoiceDate;
        final String invoiceAll;
        final String invoiceAllFel;
        final String invoiceVisitor;
        final String invoiceStatus;
        final Set<String> invoiceColumns;
        final String deliveryTable;
        final String deliveryInvoiceNo;
        final String deliveryDistributorId;
        final String visitorTable;
        final String visitorId;
        final String visitorName;
        final String visitorKind;

        Fields(Meta m) throws Queries.Missing {
            permitId = m.must("taraz", "شماره مجوز خروج", "sh_taraz");
            permitDate = m.must("taraz", "تاریخ شمسی مجوز", "date__");
            vehicleName = m.must("taraz", "خودروی مجوز", "cars_name");
            driverName = m.must("taraz", "رانندهٔ مجوز", "driver_name");
            driverId = m.must("taraz", "شناسهٔ رانندهٔ مجوز", "driver_rdf");
            plannedDistributorName = m.must("taraz", "موزع برنامه‌ریزی‌شدهٔ مجوز", "mamorp_name");
            plannedDistributorId = m.must("taraz", "شناسهٔ موزع برنامه‌ریزی‌شده", "mamorp_rdf");
            permitTable = m.qTable("taraz");

            invoiceNo = m.must("sailfact", "شمارهٔ فاکتور", "shfacfo");
            invoiceVersion = m.must("sailfact", "نسخهٔ جاری فاکتور", "rdf__");
            invoicePermit = m.must("sailfact", "پیوند فاکتور به مجوز", "sh_taraz_kh");
            invoiceDate = m.must("sailfact", "تاریخ فاکتور", "date");
            // Fail closed if either current-version status guard is absent from the target schema.
            m.must("sailfact", "وضعیت فعال فاکتور", "active");
            m.must("sailfact", "وضعیت حذف فاکتور", "Deleted", "deleted");
            invoiceAll = m.must("sailfact", "مبلغ all فاکتور", "all");
            invoiceAllFel = m.must("sailfact", "مبلغ all_fel فاکتور برای تطبیق", "all_fel");
            invoiceVisitor = m.must("sailfact", "ویزیتور منتسب به فاکتور", "vis_rdf");
            invoiceStatus = m.col("sailfact", "Status", "status");
            invoiceColumns = m.columns("sailfact");
            invoiceTable = m.qTable("sailfact");

            deliveryInvoiceNo = m.must("TaeediehErsalFactor", "شمارهٔ فاکتورِ تأیید تحویل", "Shfacfo");
            deliveryDistributorId = m.must("TaeediehErsalFactor", "موزع ثبت‌شده در تأیید تحویل", "RdfMamorPakhsh");
            deliveryTable = m.qTable("TaeediehErsalFactor");

            String resolvedVisitorTable = null;
            String resolvedVisitorId = null;
            String resolvedVisitorName = null;
            String resolvedVisitorKind = null;
            if (m.table("visitors")) {
                String id = m.col("visitors", "vis_rdf", "VisitorID");
                String name = m.col("visitors", "vis_name", "VisitorName", "name");
                if (id != null && name != null) {
                    resolvedVisitorTable = m.qTable("visitors");
                    resolvedVisitorId = id;
                    resolvedVisitorName = name;
                    resolvedVisitorKind = m.col("visitors", "kind");
                }
            }
            visitorTable = resolvedVisitorTable;
            visitorId = resolvedVisitorId;
            visitorName = resolvedVisitorName;
            visitorKind = resolvedVisitorKind;
        }
    }

    /** One row per issued taraz permit for the specified Atiran Jalali business date. */
    public static Queries.Q permitsOn(Meta m, String jalaliBusinessDate) throws Queries.Missing {
        if (Jalali.parse(jalaliBusinessDate) < 0)
            throw new Queries.Missing("تاریخ کاری شمسی برای گزارش مجوز خروج قابل تشخیص نیست");
        Fields f = new Fields(m);
        String pId = "p." + Sql.q(f.permitId);
        String permitId = "TRY_CONVERT(bigint," + pId + ")";
        String invId = "s." + Sql.q(f.invoiceNo);
        String invPermit = "s." + Sql.q(f.invoicePermit);
        String cvtPermit = "TRY_CONVERT(bigint," + invPermit + ")";
        String dateKey = Sql.dateKey(Sql.date10("p", f.permitDate));

        // Group on the permit key itself so the contract stays one row per unique sh_taraz,
        // even if a target installation exposes taraz through a non-unique view.
        String permitToday = "PermitToday AS (SELECT " + permitId + " AS [permitId]"
                + ", MAX(" + Sql.date10("p", f.permitDate) + ") AS [permitDate]"
                + ", MAX(" + Sql.txt("p", f.vehicleName, 150) + ") AS [vehicle]"
                + ", MAX(" + Sql.txt("p", f.driverName, 150) + ") AS [driver]"
                + ", MAX(TRY_CONVERT(bigint,p." + Sql.q(f.driverId) + ")) AS [driverId]"
                + ", MAX(" + Sql.txt("p", f.plannedDistributorName, 150) + ") AS [plannedDistributor]"
                + ", MAX(TRY_CONVERT(bigint,p." + Sql.q(f.plannedDistributorId) + ")) AS [plannedDistributorId]"
                + " FROM " + f.permitTable + " p WHERE " + dateKey + "=? AND " + permitId + " IS NOT NULL"
                + " GROUP BY " + permitId + ")";

        // Find invoices that have ever pointed at today's permits, then rank every saved
        // version of each candidate. Filtering Active/Deleted is deliberately AFTER ranking:
        // an older active revision must not replace a newer inactive/deleted revision.
        String candidates = "CandidateInvoices AS (SELECT DISTINCT " + invId + " AS [invoiceNo]"
                + " FROM " + f.invoiceTable + " s INNER JOIN PermitToday p"
                + " ON " + cvtPermit + "=p.[permitId])";
        String ranked = rankedInvoices(f);
        String current = currentInvoices(f);
        String totals = "InvoiceTotals AS (SELECT TRY_CONVERT(bigint,h." + Sql.q(f.invoicePermit)
                + ") AS [permitId], COUNT_BIG(1) AS [invoiceCount]"
                + ", SUM(TRY_CONVERT(decimal(19,4),h." + Sql.q(f.invoiceAll) + ")) AS [allTotal]"
                + ", SUM(TRY_CONVERT(decimal(19,4),h." + Sql.q(f.invoiceAllFel) + ")) AS [allFelTotal]"
                + ", SUM(CASE WHEN TRY_CONVERT(decimal(19,4),h." + Sql.q(f.invoiceAll)
                + ") IS NULL THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [allMissingCount]"
                + ", SUM(CASE WHEN TRY_CONVERT(decimal(19,4),h." + Sql.q(f.invoiceAllFel)
                + ") IS NULL THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [allFelMissingCount]"
                + ", SUM(CASE WHEN TRY_CONVERT(decimal(19,4),h." + Sql.q(f.invoiceAll)
                + ") IS NOT NULL AND TRY_CONVERT(decimal(19,4),h." + Sql.q(f.invoiceAllFel)
                + ") IS NOT NULL THEN TRY_CONVERT(decimal(19,4),h." + Sql.q(f.invoiceAll)
                + ")-TRY_CONVERT(decimal(19,4),h." + Sql.q(f.invoiceAllFel)
                + ") ELSE CAST(0 AS decimal(19,4)) END) AS [allDelta]"
                + ", SUM(CASE WHEN TRY_CONVERT(decimal(19,4),h." + Sql.q(f.invoiceAll)
                + ") IS NULL OR TRY_CONVERT(decimal(19,4),h." + Sql.q(f.invoiceAllFel)
                + ") IS NULL OR TRY_CONVERT(decimal(19,4),h." + Sql.q(f.invoiceAll)
                + ")<>TRY_CONVERT(decimal(19,4),h." + Sql.q(f.invoiceAllFel)
                + ") THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [amountReviewCount]"
                + " FROM CurrentInvoices h WHERE TRY_CONVERT(bigint,h." + Sql.q(f.invoicePermit)
                + ") IS NOT NULL GROUP BY TRY_CONVERT(bigint,h." + Sql.q(f.invoicePermit) + "))";

        String invoiceNumbers = "COALESCE(NULLIF(STUFF((SELECT N'، '+TRY_CONVERT(nvarchar(50),i2."
                + Sql.q(f.invoiceNo) + ") FROM CurrentInvoices i2 WHERE TRY_CONVERT(bigint,i2."
                + Sql.q(f.invoicePermit) + ")=p.[permitId] ORDER BY i2." + Sql.q(f.invoiceNo)
                + " FOR XML PATH(''), TYPE).value('.', 'nvarchar(max)'),1,2,N''),N''),N'بدون فاکتور')";

        String sql = "WITH " + permitToday + ", " + candidates + ", " + ranked + ", " + current + ", " + totals
                + " SELECT p.[permitId] AS [permitId], p.[permitDate] AS [permitDate]"
                + ", p.[vehicle] AS [vehicle], p.[driver] AS [driver], p.[driverId] AS [driverId]"
                + ", p.[plannedDistributor] AS [plannedDistributor]"
                + ", p.[plannedDistributorId] AS [plannedDistributorId]"
                + ", COALESCE(t.[invoiceCount],CAST(0 AS bigint)) AS [invoiceCount]"
                + ", " + invoiceNumbers + " AS [invoiceNumbers]"
                + ", COALESCE(t.[allTotal],CAST(0 AS decimal(19,4))) AS [allTotal]"
                + ", COALESCE(t.[allFelTotal],CAST(0 AS decimal(19,4))) AS [allFelTotal]"
                + ", COALESCE(t.[allMissingCount],CAST(0 AS bigint)) AS [allMissingCount]"
                + ", COALESCE(t.[allFelMissingCount],CAST(0 AS bigint)) AS [allFelMissingCount]"
                + ", COALESCE(t.[allDelta],CAST(0 AS decimal(19,4))) AS [allDelta]"
                + ", COALESCE(t.[amountReviewCount],CAST(0 AS bigint)) AS [amountReviewCount]"
                + " FROM PermitToday p LEFT JOIN InvoiceTotals t ON t.[permitId]=p.[permitId]"
                + " ORDER BY p.[permitDate],p.[permitId] DESC";
        return new Queries.Q(sql, Collections.<Object>singletonList(jalaliBusinessDate.trim()));
    }

    /** Current, unique invoice details for one permit; delivery approval stays separate from permit assignment. */
    public static Queries.Q invoicesForPermit(Meta m, long permitId) throws Queries.Missing {
        Fields f = new Fields(m);
        String sourceNo = "s." + Sql.q(f.invoiceNo);
        String sourcePermit = "TRY_CONVERT(bigint,s." + Sql.q(f.invoicePermit) + ")";
        String candidates = "CandidateInvoices AS (SELECT DISTINCT " + sourceNo + " AS [invoiceNo]"
                + " FROM " + f.invoiceTable + " s WHERE " + sourcePermit + "=?)";
        String ranked = rankedInvoices(f);
        String current = currentInvoices(f);

        String visitorJoin = "";
        String deliveryVisitorJoin = "";
        String visitorNameExpr = visitorLabel("i", f.invoiceVisitor, "v", f);
        String distributorNameAlias = f.visitorTable != null && f.visitorKind != null ? "vd" : null;
        String deliveryNameExpr = deliveryLabel("d", f.deliveryDistributorId, distributorNameAlias, f);
        if (f.visitorTable != null) {
            visitorJoin = " LEFT JOIN " + f.visitorTable + " v ON TRY_CONVERT(nvarchar(50),v."
                    + Sql.q(f.visitorId) + ")=TRY_CONVERT(nvarchar(50),i." + Sql.q(f.invoiceVisitor) + ")";
            if (f.visitorKind != null)
                deliveryVisitorJoin = " LEFT JOIN " + f.visitorTable + " vd ON TRY_CONVERT(nvarchar(50),vd."
                        + Sql.q(f.visitorId) + ")=TRY_CONVERT(nvarchar(50),d." + Sql.q(f.deliveryDistributorId)
                        + ") AND TRY_CONVERT(int,vd." + Sql.q(f.visitorKind) + ")=3";
        }

        String statusExpr = f.invoiceStatus == null
                ? "N'وضعیت تأیید فاکتور در schema موجود نیست'"
                : "CASE WHEN TRY_CONVERT(int,i." + Sql.q(f.invoiceStatus) + ")=1"
                + " THEN N'فاکتور تأیید شده (Status=1)' ELSE N'فاکتور تأیید نشده یا نیازمند بررسی' END";
        String deliveryStatus = "CASE WHEN d." + Sql.q(f.deliveryInvoiceNo) + " IS NULL"
                + " THEN N'تحویل در آتیران تأیید نشده'"
                + " WHEN d." + Sql.q(f.deliveryDistributorId) + " IS NULL"
                + " THEN N'تأیید ثبت شده؛ شناسهٔ موزع خالی است'"
                + " ELSE N'تأیید تحویل ثبت شده' END";
        String deliveryName = "CASE WHEN d." + Sql.q(f.deliveryInvoiceNo) + " IS NULL"
                + " THEN N'تأیید تحویل ثبت نشده'"
                + " WHEN d." + Sql.q(f.deliveryDistributorId) + " IS NULL"
                + " THEN N'ثبت تأیید بدون شناسهٔ موزع' ELSE " + deliveryNameExpr + " END";
        String allExpr = "TRY_CONVERT(decimal(19,4),i." + Sql.q(f.invoiceAll) + ")";
        String allFelExpr = "TRY_CONVERT(decimal(19,4),i." + Sql.q(f.invoiceAllFel) + ")";
        String sql = "WITH " + candidates + ", " + ranked + ", " + current
                + " SELECT TRY_CONVERT(bigint,i." + Sql.q(f.invoiceNo) + ") AS [invoiceNo]"
                + ", " + Sql.date10("i", f.invoiceDate) + " AS [invoiceDate]"
                + ", " + allExpr + " AS [allAmount], " + allFelExpr + " AS [allFelAmount]"
                + ", CASE WHEN " + allExpr + " IS NOT NULL AND " + allFelExpr
                + " IS NOT NULL THEN " + allExpr + "-" + allFelExpr + " ELSE CAST(NULL AS decimal(19,4)) END AS [allDelta]"
                + ", TRY_CONVERT(int,i." + Sql.q(f.invoiceVisitor) + ") AS [visitorId]"
                + ", " + visitorNameExpr + " AS [visitor]"
                + ", TRY_CONVERT(int,d." + Sql.q(f.deliveryDistributorId) + ") AS [confirmedDistributorId]"
                + ", " + deliveryName + " AS [confirmedDistributor]"
                + ", " + deliveryStatus + " AS [deliveryStatus]"
                + ", " + statusExpr + " AS [invoiceStatus]"
                + " FROM CurrentInvoices i LEFT JOIN " + f.deliveryTable + " d ON TRY_CONVERT(bigint,d."
                + Sql.q(f.deliveryInvoiceNo) + ")=TRY_CONVERT(bigint,i." + Sql.q(f.invoiceNo) + ")"
                + visitorJoin + deliveryVisitorJoin
                + " WHERE TRY_CONVERT(bigint,i." + Sql.q(f.invoicePermit) + ")=?"
                + " ORDER BY TRY_CONVERT(bigint,i." + Sql.q(f.invoiceNo) + ")";
        List<Object> binds = java.util.Arrays.<Object>asList(permitId, permitId);
        return new Queries.Q(sql, binds);
    }

    private static String rankedInvoices(Fields f) {
        return "RankedInvoices AS (SELECT s.*, ROW_NUMBER() OVER (PARTITION BY s."
                + Sql.q(f.invoiceNo) + " ORDER BY TRY_CONVERT(bigint,s." + Sql.q(f.invoiceVersion)
                + ") DESC) AS [__current_rank] FROM " + f.invoiceTable + " s INNER JOIN CandidateInvoices c"
                + " ON TRY_CONVERT(bigint,s." + Sql.q(f.invoiceNo) + ")=TRY_CONVERT(bigint,c.[invoiceNo]))";
    }

    private static String currentInvoices(Fields f) {
        return "CurrentInvoices AS (SELECT r.* FROM RankedInvoices r WHERE r.[__current_rank]=1"
                + Sql.activeAnd(f.invoiceColumns, "r") + Sql.softAnd(f.invoiceColumns, "r") + ")";
    }

    private static String visitorLabel(String invoiceAlias, String invoiceVisitor, String visitorAlias, Fields f) {
        String id = "TRY_CONVERT(nvarchar(50)," + invoiceAlias + "." + Sql.q(invoiceVisitor) + ")";
        String fallback = "CASE WHEN " + id + " IS NULL THEN N'بدون ویزیتور' ELSE N'شناسه ' + " + id + " END";
        if (f.visitorTable == null) return fallback;
        return "COALESCE(NULLIF(LTRIM(RTRIM(TRY_CONVERT(nvarchar(200)," + visitorAlias + "."
                + Sql.q(f.visitorName) + "))),N'')," + fallback + ")";
    }

    private static String deliveryLabel(String deliveryAlias, String deliveryVisitorId, String visitorAlias, Fields f) {
        String id = "TRY_CONVERT(nvarchar(50)," + deliveryAlias + "." + Sql.q(deliveryVisitorId) + ")";
        String fallback = "CASE WHEN " + id + " IS NULL THEN N'شناسهٔ موزع نامشخص' ELSE N'شناسه ' + " + id + " END";
        if (visitorAlias == null) return fallback;
        return "COALESCE(NULLIF(LTRIM(RTRIM(TRY_CONVERT(nvarchar(200)," + visitorAlias + "."
                + Sql.q(f.visitorName) + "))),N'')," + fallback + ")";
    }
}
