package ir.meelano.manager.core;

import ir.meelano.manager.data.Meta;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Read-only, version-aware evidence queries for the manager's daily exit-permit report. */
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

        // Delivery evidence is optional at schema resolution time. When it is unavailable,
        // report rows stay present and the status becomes «نامشخص» rather than a false negative.
        final String deliveryTable;
        final String deliveryInvoiceNo;
        final String deliveryDistributorId;
        final boolean deliveryAvailable;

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
            // The current version is selected first; only then are active/deleted guards applied.
            m.must("sailfact", "وضعیت فعال فاکتور", "active");
            m.must("sailfact", "وضعیت حذف فاکتور", "Deleted", "deleted");
            invoiceAll = m.must("sailfact", "مبلغ all فاکتور", "all");
            invoiceAllFel = m.must("sailfact", "مبلغ all_fel فاکتور برای تطبیق", "all_fel");
            invoiceVisitor = m.must("sailfact", "ویزیتور منتسب به فاکتور", "vis_rdf");
            invoiceStatus = m.col("sailfact", "Status", "status");
            invoiceColumns = m.columns("sailfact");
            invoiceTable = m.qTable("sailfact");

            String resolvedDeliveryTable = null;
            String resolvedDeliveryInvoice = null;
            String resolvedDeliveryDistributor = null;
            if (m.table("TaeediehErsalFactor")) {
                resolvedDeliveryInvoice = m.col("TaeediehErsalFactor", "Shfacfo");
                resolvedDeliveryDistributor = m.col("TaeediehErsalFactor", "RdfMamorPakhsh");
                if (resolvedDeliveryInvoice != null && resolvedDeliveryDistributor != null)
                    resolvedDeliveryTable = m.qTable("TaeediehErsalFactor");
            }
            deliveryTable = resolvedDeliveryTable;
            deliveryInvoiceNo = resolvedDeliveryInvoice;
            deliveryDistributorId = resolvedDeliveryDistributor;
            deliveryAvailable = deliveryTable != null;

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
        List<Object> binds = new ArrayList<>();
        String permitCte = permitCte(f, Sql.dateKey(Sql.date10("p", f.permitDate)) + "=?");
        binds.add(jalaliBusinessDate.trim());
        String evidenceCtes = evidenceCtes(f);

        String allMissing = "(e.[allAmount] IS NULL OR e.[allFelAmount] IS NULL)";
        String amountReview = "(" + allMissing + " OR e.[allDelta] IS NULL OR e.[allDelta]<>0)";
        String deliveryState = deliveryStateExpr(f, "e");
        String distributorState = distributorComparisonExpr(f, "e");
        String issue = "(" + amountReview
                + " OR " + deliveryState + "<>" + ExitPermitEvidence.DELIVERY_CONFIRMED
                + " OR " + distributorState + "<>" + ExitPermitEvidence.DISTRIBUTOR_MATCH
                + " OR e.[visitorId] IS NULL OR e.[invoiceStatusRaw] IS NULL OR e.[permitDataConflict]<>0)";

        String invoiceTotals = "InvoiceTotals AS (SELECT e.[permitId] AS [permitId]"
                + ", COUNT_BIG(1) AS [invoiceCount]"
                + ", SUM(e.[allAmount]) AS [allTotal]"
                + ", SUM(e.[allFelAmount]) AS [allFelTotal]"
                + ", SUM(CASE WHEN e.[allAmount] IS NULL THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [allMissingCount]"
                + ", SUM(CASE WHEN e.[allFelAmount] IS NULL THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [allFelMissingCount]"
                + ", SUM(CASE WHEN " + amountReview + " THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [amountReviewCount]"
                + ", SUM(CASE WHEN " + deliveryState + "=" + ExitPermitEvidence.DELIVERY_CONFIRMED + " THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [deliveryConfirmedCount]"
                + ", SUM(CASE WHEN " + deliveryState + "=" + ExitPermitEvidence.DELIVERY_UNREGISTERED + " THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [deliveryUnregisteredCount]"
                + ", SUM(CASE WHEN " + deliveryState + "=" + ExitPermitEvidence.DELIVERY_UNKNOWN + " THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [deliveryUnknownCount]"
                + ", SUM(CASE WHEN " + deliveryState + "=" + ExitPermitEvidence.DELIVERY_CONFLICT + " THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [deliveryConflictCount]"
                + ", SUM(CASE WHEN " + distributorState + "=" + ExitPermitEvidence.DISTRIBUTOR_MATCH + " THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [distributorMatchCount]"
                + ", SUM(CASE WHEN " + distributorState + "=" + ExitPermitEvidence.DISTRIBUTOR_MISMATCH + " THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [distributorMismatchCount]"
                + ", SUM(CASE WHEN " + distributorState + "=" + ExitPermitEvidence.DISTRIBUTOR_UNKNOWN + " THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [distributorUnknownCount]"
                + ", SUM(CASE WHEN e.[visitorId] IS NULL THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [visitorMissingCount]"
                + ", SUM(CASE WHEN e.[invoiceStatusRaw] IS NULL THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [statusMissingCount]"
                + ", SUM(CASE WHEN e.[permitDataConflict]<>0 THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [permitDataConflictCount]"
                + ", SUM(CASE WHEN " + issue + " THEN CAST(1 AS bigint) ELSE CAST(0 AS bigint) END) AS [exceptionInvoiceCount]"
                + ", SUM(CASE WHEN e.[allAmount] IS NOT NULL AND e.[allFelAmount] IS NOT NULL"
                + " THEN e.[allDelta] ELSE CAST(NULL AS decimal(38,4)) END) AS [allDelta]"
                + " FROM InvoiceEvidence e GROUP BY e.[permitId])";

        String invoiceNumbers = "COALESCE(NULLIF(STUFF((SELECT N'، '+TRY_CONVERT(nvarchar(50),i2.[invoiceNo])"
                + " FROM InvoiceEvidence i2 WHERE i2.[permitId]=p.[permitId] ORDER BY i2.[invoiceNo]"
                + " FOR XML PATH(''), TYPE).value('.', 'nvarchar(max)'),1,2,N''),N''),N'بدون فاکتور')";

        String sql = "WITH " + permitCte + ", " + evidenceCtes + ", " + invoiceTotals
                + " SELECT p.[permitId] AS [permitId], p.[permitDate] AS [permitDate]"
                + ", p.[vehicle] AS [vehicle], p.[driver] AS [driver], p.[driverId] AS [driverId]"
                + ", p.[plannedDistributor] AS [plannedDistributor]"
                + ", p.[plannedDistributorId] AS [plannedDistributorId]"
                + ", p.[permitDataConflict] AS [permitDataConflict]"
                + ", COALESCE(t.[invoiceCount],CAST(0 AS bigint)) AS [invoiceCount]"
                + ", " + invoiceNumbers + " AS [invoiceNumbers]"
                // Do not COALESCE the monetary SUMs: NULL means no source amount was recorded.
                + ", t.[allTotal] AS [allTotal], t.[allFelTotal] AS [allFelTotal]"
                + ", COALESCE(t.[allMissingCount],CAST(0 AS bigint)) AS [allMissingCount]"
                + ", COALESCE(t.[allFelMissingCount],CAST(0 AS bigint)) AS [allFelMissingCount]"
                + ", COALESCE(t.[amountReviewCount],CAST(0 AS bigint)) AS [amountReviewCount]"
                + ", COALESCE(t.[deliveryConfirmedCount],CAST(0 AS bigint)) AS [deliveryConfirmedCount]"
                + ", COALESCE(t.[deliveryUnregisteredCount],CAST(0 AS bigint)) AS [deliveryUnregisteredCount]"
                + ", COALESCE(t.[deliveryUnknownCount],CAST(0 AS bigint)) AS [deliveryUnknownCount]"
                + ", COALESCE(t.[deliveryConflictCount],CAST(0 AS bigint)) AS [deliveryConflictCount]"
                + ", COALESCE(t.[distributorMatchCount],CAST(0 AS bigint)) AS [distributorMatchCount]"
                + ", COALESCE(t.[distributorMismatchCount],CAST(0 AS bigint)) AS [distributorMismatchCount]"
                + ", COALESCE(t.[distributorUnknownCount],CAST(0 AS bigint)) AS [distributorUnknownCount]"
                + ", COALESCE(t.[visitorMissingCount],CAST(0 AS bigint)) AS [visitorMissingCount]"
                + ", COALESCE(t.[statusMissingCount],CAST(0 AS bigint)) AS [statusMissingCount]"
                + ", COALESCE(t.[permitDataConflictCount],CAST(0 AS bigint)) AS [permitDataConflictCount]"
                + ", COALESCE(t.[exceptionInvoiceCount],CAST(0 AS bigint)) AS [exceptionInvoiceCount]"
                + ", t.[allDelta] AS [allDelta]"
                + " FROM PermitToday p LEFT JOIN InvoiceTotals t ON t.[permitId]=p.[permitId]"
                + " ORDER BY COALESCE(t.[exceptionInvoiceCount],0) DESC,p.[permitDate],p.[permitId] DESC";
        return new Queries.Q(sql, binds);
    }

    /** Unique, current invoice evidence for one permit; no child table can multiply its amounts. */
    public static Queries.Q invoicesForPermit(Meta m, long permitId) throws Queries.Missing {
        if (permitId <= 0) throw new Queries.Missing("شمارهٔ مجوز برای بازکردن ریز فاکتورها معتبر نیست");
        Fields f = new Fields(m);
        String permitCte = permitCte(f, "TRY_CONVERT(bigint,p." + Sql.q(f.permitId) + ")=?");
        String evidenceCtes = evidenceCtes(f);
        List<Object> binds = Collections.<Object>singletonList(permitId);

        String visitorJoin = "";
        String deliveryVisitorJoin = "";
        String visitorNameExpr = visitorLabel("e", "visitorId", "v", f);
        if (f.visitorTable != null) {
            visitorJoin = " LEFT JOIN " + f.visitorTable + " v ON TRY_CONVERT(bigint,v."
                    + Sql.q(f.visitorId) + ")=e.[visitorId]";
            if (f.visitorKind != null)
                deliveryVisitorJoin = " LEFT JOIN " + f.visitorTable + " vd ON TRY_CONVERT(bigint,vd."
                        + Sql.q(f.visitorId) + ")=e.[confirmedDistributorId] AND TRY_CONVERT(int,vd."
                        + Sql.q(f.visitorKind) + ")=3";
        }
        String plannedName = "COALESCE(NULLIF(LTRIM(RTRIM(e.[plannedDistributor])),N''),"
                + "CASE WHEN e.[plannedDistributorId] IS NULL THEN N'شناسهٔ موزع مجوز نامشخص'"
                + " ELSE N'شناسه ' + TRY_CONVERT(nvarchar(50),e.[plannedDistributorId]) END)";
        String confirmedName = deliveryConfirmedNameExpr(f);
        String sql = "WITH " + permitCte + ", " + evidenceCtes
                + " SELECT e.[invoiceNo] AS [invoiceNo], e.[invoiceDate] AS [invoiceDate]"
                + ", e.[allAmount] AS [allAmount], e.[allFelAmount] AS [allFelAmount], e.[allDelta] AS [allDelta]"
                + ", e.[visitorId] AS [visitorId], " + visitorNameExpr + " AS [visitor]"
                + ", e.[plannedDistributorId] AS [plannedDistributorId], " + plannedName + " AS [plannedDistributor]"
                + ", e.[confirmedDistributorId] AS [confirmedDistributorId], " + confirmedName + " AS [confirmedDistributor]"
                + ", e.[deliveryRowCount] AS [deliveryRowCount]"
                + ", " + deliveryStateExpr(f, "e") + " AS [deliveryStateCode]"
                + ", " + deliveryStatusText(f, "e") + " AS [deliveryStatus]"
                + ", " + deliveryReasonText(f, "e") + " AS [deliveryReason]"
                + ", " + distributorComparisonExpr(f, "e") + " AS [distributorComparisonCode]"
                + ", " + distributorComparisonText(f, "e") + " AS [distributorComparison]"
                + ", e.[invoiceStatusRaw] AS [invoiceStatusRaw]"
                + ", CAST(N'" + (f.invoiceStatus == null ? "ستون Status در schema نیست" : "در schema موجود است") + "' AS nvarchar(60)) AS [invoiceStatusAvailable]"
                + ", e.[permitDataConflict] AS [permitDataConflict]"
                + " FROM InvoiceEvidence e" + visitorJoin + deliveryVisitorJoin
                + " ORDER BY e.[invoiceNo]";
        return new Queries.Q(sql, binds);
    }

    /** Permit record variants are counted before a single, explicit row per sh_taraz is exposed. */
    private static String permitCte(Fields f, String condition) {
        String permitKey = "TRY_CONVERT(bigint,p." + Sql.q(f.permitId) + ")";
        String vehicle = Sql.txt("p", f.vehicleName, 150);
        String driver = Sql.txt("p", f.driverName, 150);
        String driverId = "NULLIF(TRY_CONVERT(bigint,p." + Sql.q(f.driverId) + "),0)";
        String plannedName = Sql.txt("p", f.plannedDistributorName, 150);
        String plannedId = "NULLIF(TRY_CONVERT(bigint,p." + Sql.q(f.plannedDistributorId) + "),0)";
        String vehicleVariants = distinctTextCount(vehicle);
        String driverVariants = distinctTextCount(driver);
        String driverIdVariants = "COUNT(DISTINCT " + driverId + ")";
        String plannedNameVariants = distinctTextCount(plannedName);
        String plannedIdVariants = "COUNT(DISTINCT " + plannedId + ")";
        String where = condition == null || condition.trim().isEmpty() ? "" : " WHERE (" + condition + ")";
        return "PermitSource AS (SELECT " + permitKey + " AS [permitId]"
                + ", MAX(" + Sql.date10("p", f.permitDate) + ") AS [permitDate]"
                + ", MAX(" + vehicle + ") AS [vehicleRaw], MAX(" + driver + ") AS [driverRaw]"
                + ", MAX(" + driverId + ") AS [driverIdRaw]"
                + ", MAX(" + plannedName + ") AS [plannedDistributorRaw]"
                + ", MAX(" + plannedId + ") AS [plannedDistributorIdRaw]"
                + ", COUNT_BIG(1) AS [permitRowCount]"
                + ", " + vehicleVariants + " AS [vehicleVariantCount]"
                + ", " + driverVariants + " AS [driverVariantCount]"
                + ", " + driverIdVariants + " AS [driverIdVariantCount]"
                + ", " + plannedNameVariants + " AS [plannedDistributorNameVariantCount]"
                + ", " + plannedIdVariants + " AS [plannedDistributorIdVariantCount]"
                + " FROM " + f.permitTable + " p" + where + " AND " + permitKey + " IS NOT NULL"
                + " GROUP BY " + permitKey + "), PermitToday AS (SELECT ps.[permitId],ps.[permitDate]"
                + ", CASE WHEN ps.[vehicleVariantCount]>1 THEN N'متعارض بین ردیف‌های taraz' ELSE ps.[vehicleRaw] END AS [vehicle]"
                + ", CASE WHEN ps.[driverVariantCount]>1 THEN N'متعارض بین ردیف‌های taraz' ELSE ps.[driverRaw] END AS [driver]"
                + ", CASE WHEN ps.[driverIdVariantCount]=1 THEN ps.[driverIdRaw] ELSE CAST(NULL AS bigint) END AS [driverId]"
                + ", CASE WHEN ps.[plannedDistributorNameVariantCount]>1 THEN N'متعارض بین ردیف‌های taraz' ELSE ps.[plannedDistributorRaw] END AS [plannedDistributor]"
                + ", CASE WHEN ps.[plannedDistributorIdVariantCount]=1 THEN ps.[plannedDistributorIdRaw] ELSE CAST(NULL AS bigint) END AS [plannedDistributorId]"
                + ", ps.[plannedDistributorIdVariantCount] AS [plannedDistributorIdVariantCount]"
                + ", CASE WHEN ps.[vehicleVariantCount]>1 OR ps.[driverVariantCount]>1"
                + " OR ps.[driverIdVariantCount]>1 OR ps.[plannedDistributorNameVariantCount]>1"
                + " OR ps.[plannedDistributorIdVariantCount]>1 THEN 1 ELSE 0 END AS [permitDataConflict]"
                + " FROM PermitSource ps)";
    }

    private static String distinctTextCount(String expression) {
        return "COUNT(DISTINCT NULLIF(LTRIM(RTRIM(" + expression + ")),N''))";
    }

    private static String evidenceCtes(Fields f) {
        return candidateInvoices(f) + ", " + rankedInvoices(f) + ", " + currentInvoices(f)
                + ", " + deliveryEvidence(f) + ", " + invoiceEvidence(f);
    }

    private static String candidateInvoices(Fields f) {
        String no = "TRY_CONVERT(bigint,s." + Sql.q(f.invoiceNo) + ")";
        String permit = "TRY_CONVERT(bigint,s." + Sql.q(f.invoicePermit) + ")";
        return "CandidateInvoices AS (SELECT DISTINCT " + no + " AS [invoiceNo]"
                + " FROM " + f.invoiceTable + " s INNER JOIN PermitToday p ON " + permit + "=p.[permitId]"
                + " WHERE " + no + " IS NOT NULL)";
    }

    private static String rankedInvoices(Fields f) {
        String no = "TRY_CONVERT(bigint,s." + Sql.q(f.invoiceNo) + ")";
        return "RankedInvoices AS (SELECT s.*, ROW_NUMBER() OVER (PARTITION BY " + no
                + " ORDER BY TRY_CONVERT(bigint,s." + Sql.q(f.invoiceVersion)
                + ") DESC) AS [__current_rank] FROM " + f.invoiceTable + " s INNER JOIN CandidateInvoices c"
                + " ON " + no + "=c.[invoiceNo])";
    }

    private static String currentInvoices(Fields f) {
        return "CurrentInvoices AS (SELECT r.* FROM RankedInvoices r WHERE r.[__current_rank]=1"
                + Sql.activeAnd(f.invoiceColumns, "r") + Sql.softAnd(f.invoiceColumns, "r") + ")";
    }

    /** One grouped evidence row per invoice number; the join cannot multiply invoice amounts. */
    private static String deliveryEvidence(Fields f) {
        if (!f.deliveryAvailable) {
            return "DeliveryEvidence AS (SELECT CAST(NULL AS bigint) AS [invoiceNo]"
                    + ",CAST(NULL AS bigint) AS [deliveryRowCount]"
                    + ",CAST(NULL AS bigint) AS [distributorVariantCount]"
                    + ",CAST(NULL AS bigint) AS [confirmedDistributorId] WHERE 1=0)";
        }
        String invoice = "TRY_CONVERT(bigint,d." + Sql.q(f.deliveryInvoiceNo) + ")";
        String distributor = "NULLIF(TRY_CONVERT(bigint,d." + Sql.q(f.deliveryDistributorId) + "),0)";
        return "DeliveryEvidence AS (SELECT " + invoice + " AS [invoiceNo]"
                + ",COUNT_BIG(1) AS [deliveryRowCount]"
                + ",COUNT(DISTINCT " + distributor + ") AS [distributorVariantCount]"
                + ",MAX(" + distributor + ") AS [confirmedDistributorId]"
                + " FROM " + f.deliveryTable + " d WHERE " + invoice + " IS NOT NULL"
                + " GROUP BY " + invoice + ")";
    }

    private static String invoiceEvidence(Fields f) {
        String invoiceNo = "TRY_CONVERT(bigint,h." + Sql.q(f.invoiceNo) + ")";
        String permitId = "TRY_CONVERT(bigint,h." + Sql.q(f.invoicePermit) + ")";
        String all = "TRY_CONVERT(decimal(19,4),h." + Sql.q(f.invoiceAll) + ")";
        String allFel = "TRY_CONVERT(decimal(19,4),h." + Sql.q(f.invoiceAllFel) + ")";
        String visitor = "NULLIF(TRY_CONVERT(bigint,h." + Sql.q(f.invoiceVisitor) + "),0)";
        String status = f.invoiceStatus == null ? "CAST(NULL AS nvarchar(60))"
                : "NULLIF(LTRIM(RTRIM(TRY_CONVERT(nvarchar(60),h." + Sql.q(f.invoiceStatus) + "))),N'')";
        return "InvoiceEvidence AS (SELECT " + invoiceNo + " AS [invoiceNo]"
                + "," + permitId + " AS [permitId]"
                + "," + Sql.date10("h", f.invoiceDate) + " AS [invoiceDate]"
                + "," + all + " AS [allAmount]," + allFel + " AS [allFelAmount]"
                + ",CASE WHEN " + all + " IS NOT NULL AND " + allFel + " IS NOT NULL"
                + " THEN " + all + "-" + allFel + " ELSE CAST(NULL AS decimal(38,4)) END AS [allDelta]"
                + "," + visitor + " AS [visitorId]," + status + " AS [invoiceStatusRaw]"
                + ",p.[plannedDistributor] AS [plannedDistributor]"
                + ",p.[plannedDistributorId] AS [plannedDistributorId]"
                + ",p.[plannedDistributorIdVariantCount] AS [plannedDistributorIdVariantCount]"
                + ",p.[permitDataConflict] AS [permitDataConflict]"
                + ",d.[deliveryRowCount] AS [deliveryRowCount]"
                + ",d.[distributorVariantCount] AS [distributorVariantCount]"
                + ",d.[confirmedDistributorId] AS [confirmedDistributorId]"
                + " FROM CurrentInvoices h INNER JOIN PermitToday p ON " + permitId + "=p.[permitId]"
                + " LEFT JOIN DeliveryEvidence d ON d.[invoiceNo]=" + invoiceNo + ")";
    }

    private static String deliveryStateExpr(Fields f, String alias) {
        String prefix = alias + ".";
        String rows = prefix + "[deliveryRowCount]";
        String confirmed = prefix + "[confirmedDistributorId]";
        String planned = prefix + "[plannedDistributorId]";
        String variants = prefix + "[plannedDistributorIdVariantCount]";
        String distVariants = prefix + "[distributorVariantCount]";
        if (!f.deliveryAvailable) return "" + ExitPermitEvidence.DELIVERY_UNKNOWN;
        return "CASE WHEN " + rows + " IS NULL THEN " + ExitPermitEvidence.DELIVERY_UNREGISTERED
                + " WHEN " + rows + ">1 OR " + distVariants + ">1 OR " + variants + ">1"
                + " OR (" + planned + " IS NOT NULL AND " + confirmed + " IS NOT NULL AND " + planned + "<>" + confirmed + ")"
                + " THEN " + ExitPermitEvidence.DELIVERY_CONFLICT
                + " WHEN " + confirmed + " IS NULL THEN " + ExitPermitEvidence.DELIVERY_UNKNOWN
                + " ELSE " + ExitPermitEvidence.DELIVERY_CONFIRMED + " END";
    }

    private static String distributorComparisonExpr(Fields f, String alias) {
        if (!f.deliveryAvailable) return "" + ExitPermitEvidence.DISTRIBUTOR_UNKNOWN;
        String rows = alias + ".[deliveryRowCount]";
        String planned = alias + ".[plannedDistributorId]";
        String confirmed = alias + ".[confirmedDistributorId]";
        String variants = alias + ".[plannedDistributorIdVariantCount]";
        String distVariants = alias + ".[distributorVariantCount]";
        return "CASE WHEN " + rows + " IS NULL THEN " + ExitPermitEvidence.DISTRIBUTOR_UNREGISTERED
                + " WHEN " + rows + ">1 OR " + variants + ">1 OR " + distVariants + ">1 THEN " + ExitPermitEvidence.DISTRIBUTOR_CONFLICT
                + " WHEN " + planned + " IS NULL OR " + confirmed + " IS NULL THEN " + ExitPermitEvidence.DISTRIBUTOR_UNKNOWN
                + " WHEN " + planned + "=" + confirmed + " THEN " + ExitPermitEvidence.DISTRIBUTOR_MATCH
                + " ELSE " + ExitPermitEvidence.DISTRIBUTOR_MISMATCH + " END";
    }

    private static String deliveryStatusText(Fields f, String alias) {
        String state = deliveryStateExpr(f, alias);
        return "CASE " + state
                + " WHEN " + ExitPermitEvidence.DELIVERY_CONFIRMED + " THEN N'تأییدشده: یک ثبت در منبع تأیید تحویل'"
                + " WHEN " + ExitPermitEvidence.DELIVERY_UNREGISTERED + " THEN N'ثبت‌نشده در منبع تأیید تحویل'"
                + " WHEN " + ExitPermitEvidence.DELIVERY_CONFLICT + " THEN N'متعارض: چند ثبت یا ناسازگاری موزع'"
                + " ELSE N'نامشخص: منبع یا شناسهٔ موزع کامل نیست' END";
    }

    private static String deliveryReasonText(Fields f, String alias) {
        if (!f.deliveryAvailable)
            return "N'منبع TaeediehErsalFactor.Shfacfo / RdfMamorPakhsh در schema موجود نیست'";
        String rows = alias + ".[deliveryRowCount]";
        String confirmed = alias + ".[confirmedDistributorId]";
        String planned = alias + ".[plannedDistributorId]";
        String variants = alias + ".[plannedDistributorIdVariantCount]";
        String distVariants = alias + ".[distributorVariantCount]";
        return "CASE WHEN " + rows + " IS NULL THEN N'ردیفی برای این شمارهٔ فاکتور در TaeediehErsalFactor.Shfacfo پیدا نشد'"
                + " WHEN " + rows + ">1 OR " + distVariants + ">1 THEN N'چند ردیف/شناسهٔ موزع برای فاکتور در TaeediehErsalFactor ثبت شده است'"
                + " WHEN " + variants + ">1 THEN N'شناسهٔ موزع مجوز در ردیف‌های taraz متعارض است'"
                + " WHEN " + confirmed + " IS NULL THEN N'ردیف تأیید وجود دارد، اما RdfMamorPakhsh خالی یا نامعتبر است'"
                + " WHEN " + planned + " IS NULL THEN N'تأیید ثبت شده؛ taraz.mamorp_rdf برای مقایسه ناموجود است'"
                + " WHEN " + planned + "<>" + confirmed + " THEN N'شناسهٔ موزع متفاوت است: taraz.mamorp_rdf در برابر TaeediehErsalFactor.RdfMamorPakhsh'"
                + " ELSE N'شناسه‌ها مطابق‌اند • taraz.mamorp_rdf / TaeediehErsalFactor.RdfMamorPakhsh' END";
    }

    private static String distributorComparisonText(Fields f, String alias) {
        String code = distributorComparisonExpr(f, alias);
        return "CASE " + code
                + " WHEN " + ExitPermitEvidence.DISTRIBUTOR_MATCH + " THEN N'مطابق'"
                + " WHEN " + ExitPermitEvidence.DISTRIBUTOR_MISMATCH + " THEN N'متفاوت'"
                + " WHEN " + ExitPermitEvidence.DISTRIBUTOR_UNREGISTERED + " THEN N'ثبت‌نشده'"
                + " WHEN " + ExitPermitEvidence.DISTRIBUTOR_CONFLICT + " THEN N'متعارض'"
                + " ELSE N'نامشخص' END";
    }

    private static String visitorLabel(String alias, String idKey, String visitorAlias, Fields f) {
        String id = alias + ".[" + idKey + "]";
        String fallback = "CASE WHEN " + id + " IS NULL THEN N'بدون ویزیتور' ELSE N'شناسه ' + TRY_CONVERT(nvarchar(50)," + id + ") END";
        if (f.visitorTable == null) return fallback;
        return "COALESCE(NULLIF(LTRIM(RTRIM(TRY_CONVERT(nvarchar(200)," + visitorAlias + "."
                + Sql.q(f.visitorName) + "))),N'')," + fallback + ")";
    }

    private static String deliveryConfirmedNameExpr(Fields f) {
        String id = "e.[confirmedDistributorId]";
        String fallback = "CASE WHEN " + id + " IS NULL THEN N'شناسهٔ موزع نامشخص' ELSE N'شناسه ' + TRY_CONVERT(nvarchar(50)," + id + ") END";
        if (f.visitorTable == null || f.visitorKind == null) return fallback;
        return "COALESCE(NULLIF(LTRIM(RTRIM(TRY_CONVERT(nvarchar(200),vd." + Sql.q(f.visitorName)
                + "))),N'')," + fallback + ")";
    }
}
