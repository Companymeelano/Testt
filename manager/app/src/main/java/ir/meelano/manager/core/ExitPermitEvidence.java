package ir.meelano.manager.core;

import ir.meelano.manager.data.Row;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Shared evidence classifications and exact-value helpers for the exit-permit report. */
public final class ExitPermitEvidence {
    private ExitPermitEvidence() { }

    public static final int DELIVERY_UNREGISTERED = 1;
    public static final int DELIVERY_UNKNOWN = 2;
    public static final int DELIVERY_CONFIRMED = 3;
    public static final int DELIVERY_CONFLICT = 4;

    public static final int DISTRIBUTOR_UNKNOWN = 0;
    public static final int DISTRIBUTOR_UNREGISTERED = 1;
    public static final int DISTRIBUTOR_MATCH = 2;
    public static final int DISTRIBUTOR_MISMATCH = 3;
    public static final int DISTRIBUTOR_CONFLICT = 4;

    public static final String FILTER_ALL = "all";
    public static final String FILTER_AMOUNT = "amount";
    public static final String FILTER_UNREGISTERED = "unregistered";
    public static final String FILTER_DISTRIBUTOR = "distributor";
    public static final String FILTER_UNKNOWN = "unknown";
    public static final String FILTER_FIELDS = "fields";

    /**
     * Classify delivery evidence without claiming physical delivery from an absent database row.
     * A duplicate record is an exception even when the duplicate values happen to agree.
     */
    public static int deliveryState(boolean sourceAvailable, Long evidenceRows,
                                    boolean conflictingRecordsOrPlan, Long plannedDistributorId,
                                    Long recordedDistributorId) {
        if (!sourceAvailable) return DELIVERY_UNKNOWN;
        if (evidenceRows == null || evidenceRows <= 0L) return DELIVERY_UNREGISTERED;
        if (conflictingRecordsOrPlan || evidenceRows > 1L
                || (plannedDistributorId != null && recordedDistributorId != null
                && !plannedDistributorId.equals(recordedDistributorId))) return DELIVERY_CONFLICT;
        if (recordedDistributorId == null || recordedDistributorId <= 0L) return DELIVERY_UNKNOWN;
        return DELIVERY_CONFIRMED;
    }

    /** Compare the permit's planned ID with the ID recorded by the delivery-evidence table. */
    public static int distributorComparison(boolean sourceAvailable, Long evidenceRows,
                                            boolean conflictingRecordsOrPlan, Long plannedId,
                                            Long recordedId) {
        if (!sourceAvailable) return DISTRIBUTOR_UNKNOWN;
        if (evidenceRows == null || evidenceRows <= 0L) return DISTRIBUTOR_UNREGISTERED;
        if (conflictingRecordsOrPlan || evidenceRows > 1L) return DISTRIBUTOR_CONFLICT;
        if (plannedId == null || plannedId <= 0L || recordedId == null || recordedId <= 0L)
            return DISTRIBUTOR_UNKNOWN;
        return plannedId.equals(recordedId) ? DISTRIBUTOR_MATCH : DISTRIBUTOR_MISMATCH;
    }

    public static String deliveryLabel(int code) {
        switch (code) {
            case DELIVERY_CONFIRMED: return "تأییدشده";
            case DELIVERY_UNREGISTERED: return "ثبت‌نشده";
            case DELIVERY_CONFLICT: return "متعارض";
            default: return "نامشخص";
        }
    }

    public static String distributorLabel(int code) {
        switch (code) {
            case DISTRIBUTOR_MATCH: return "مطابق";
            case DISTRIBUTOR_MISMATCH: return "متفاوت";
            case DISTRIBUTOR_UNREGISTERED: return "ثبت‌نشده";
            case DISTRIBUTOR_CONFLICT: return "متعارض";
            default: return "نامشخص";
        }
    }

    /** Null-preserving exact sum. Null means every source value was absent, not a zero total. */
    public static BigDecimal sumPresent(List<Row> rows, String key) {
        BigDecimal total = BigDecimal.ZERO;
        boolean present = false;
        if (rows != null) {
            for (Row row : rows) {
                if (row == null) continue;
                BigDecimal value = row.bd(key);
                if (value == null) continue;
                total = total.add(value);
                present = true;
            }
        }
        return present ? total : null;
    }

    public static long countMissing(List<Row> rows, String key) {
        long missing = 0;
        if (rows != null) for (Row row : rows)
            if (row == null || row.bd(key) == null) missing++;
        return missing;
    }

    /** True when an amount is absent or the two separately sourced fields disagree. */
    public static boolean hasAmountIssue(Row row) {
        if (row == null) return true;
        BigDecimal all = row.bd("allAmount");
        BigDecimal allFel = row.bd("allFelAmount");
        if (all == null || allFel == null) return true;
        BigDecimal delta = row.bd("allDelta");
        return delta == null || delta.compareTo(BigDecimal.ZERO) != 0;
    }

    /** Machine-readable filter helper used by both the permit queue and invoice drill-down. */
    public static boolean matchesFilter(Row row, String filter) {
        if (row == null || filter == null || FILTER_ALL.equals(filter)) return true;
        // Permit summary rows carry aggregate counts; invoice detail rows carry state codes.
        boolean summary = row.containsKey("invoiceCount") && !row.containsKey("deliveryStateCode");
        if (FILTER_AMOUNT.equals(filter))
            return summary ? row.l("amountReviewCount") > 0 : hasAmountIssue(row);
        if (summary) {
            if (FILTER_UNREGISTERED.equals(filter)) return row.l("deliveryUnregisteredCount") > 0;
            if (FILTER_DISTRIBUTOR.equals(filter)) return row.l("deliveryConflictCount") > 0
                    || row.l("distributorMismatchCount") > 0;
            if (FILTER_UNKNOWN.equals(filter)) return row.l("deliveryUnknownCount") > 0
                    || row.l("distributorUnknownCount") > 0;
            if (FILTER_FIELDS.equals(filter)) return row.l("visitorMissingCount") > 0
                    || row.l("statusMissingCount") > 0 || row.l("permitDataConflictCount") > 0
                    || row.l("permitDataConflict") > 0;
            return true;
        }
        int delivery = row.i("deliveryStateCode");
        int distributor = row.i("distributorComparisonCode");
        if (FILTER_UNREGISTERED.equals(filter)) return delivery == DELIVERY_UNREGISTERED;
        if (FILTER_DISTRIBUTOR.equals(filter))
            return delivery == DELIVERY_CONFLICT || distributor == DISTRIBUTOR_MISMATCH
                    || distributor == DISTRIBUTOR_CONFLICT;
        if (FILTER_UNKNOWN.equals(filter))
            return delivery == DELIVERY_UNKNOWN || distributor == DISTRIBUTOR_UNKNOWN;
        if (FILTER_FIELDS.equals(filter))
            return !row.has("visitorId") || row.i("visitorId") <= 0
                    || !row.has("invoiceStatusRaw") || row.i("permitDataConflict") != 0;
        return true;
    }

    /** Human-readable exception reasons; each reason names its source and avoids financial inference. */
    public static List<String> exceptionReasons(Row row) {
        List<String> reasons = new ArrayList<>();
        if (row == null) {
            reasons.add("ردیف فاکتور در دسترس نیست");
            return reasons;
        }
        BigDecimal all = row.bd("allAmount");
        BigDecimal allFel = row.bd("allFelAmount");
        BigDecimal delta = row.bd("allDelta");
        if (all == null) reasons.add("مقدار all ناموجود • sailfact.all");
        if (allFel == null) reasons.add("مقدار all_fel ناموجود • sailfact.all_fel");
        if (all != null && allFel != null && delta != null && delta.compareTo(BigDecimal.ZERO) != 0)
            reasons.add("اختلاف all و all_fel • sailfact.all / sailfact.all_fel");

        int delivery = row.i("deliveryStateCode");
        String deliveryReason = row.s("deliveryReason");
        if (delivery != DELIVERY_CONFIRMED)
            reasons.add(deliveryReason.isEmpty() ? "وضعیت تأیید تحویل: " + deliveryLabel(delivery) : deliveryReason);
        int distributor = row.i("distributorComparisonCode");
        if (distributor == DISTRIBUTOR_UNKNOWN && delivery == DELIVERY_CONFIRMED)
            reasons.add("مقایسهٔ موزع نامشخص • taraz.mamorp_rdf / TaeediehErsalFactor.RdfMamorPakhsh");
        if (distributor == DISTRIBUTOR_MISMATCH)
            reasons.add("شناسهٔ موزع مجوز و موزع ثبت‌شده متفاوت است • taraz.mamorp_rdf / TaeediehErsalFactor.RdfMamorPakhsh");
        if (distributor == DISTRIBUTOR_CONFLICT && delivery == DELIVERY_CONFIRMED)
            reasons.add("چند مقدار موزع در منبع تأیید تحویل • TaeediehErsalFactor.RdfMamorPakhsh");
        if (!row.has("visitorId") || row.i("visitorId") <= 0)
            reasons.add("ویزیتور فاکتور ناموجود • sailfact.vis_rdf");
        if (!row.has("invoiceStatusRaw"))
            reasons.add("مقدار خام Status ناموجود • sailfact.Status (بدون تفسیر حسابداری)");
        if (row.i("permitDataConflict") != 0)
            reasons.add("اطلاعات مجوز بین ردیف‌های taraz متعارض است • taraz");
        return reasons;
    }
}
