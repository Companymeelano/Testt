package ir.meelano.manager.core;

import java.math.BigDecimal;

/** Exact quantity comparison rules shared by warehouse count summaries and detail views. */
public final class WarehouseCountMath {
    private static final BigDecimal VARIANCE_EPSILON = new BigDecimal("0.001");

    private WarehouseCountMath() { }

    /** Differences at or below one thousandth are within the counting tolerance. */
    public static boolean hasVariance(BigDecimal difference) {
        return difference != null && difference.abs().compareTo(VARIANCE_EPSILON) > 0;
    }
}
