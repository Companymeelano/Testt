package ir.meelano.manager.core;

import java.math.BigDecimal;

/** Pure stock-band classification used by the product list and covered by unit tests. */
public final class ProductStockStatus {
    private static final double EPSILON = 0.000001d;

    private ProductStockStatus() { }

    public enum Band {
        UNKNOWN,
        NEGATIVE,
        OUT,
        REORDER,
        LOW,
        NORMAL
    }

    /**
     * Classify stock using Atiran's piece-based reorder point and the existing five-major-unit
     * low-stock threshold. The caller passes a warehouse quantity as both quantity measures only
     * when no comparable per-warehouse reorder point is available.
     */
    public static Band classify(boolean known, double majorUnits, double pieces,
                                double reorderPointPieces, double lowThresholdMajorUnits) {
        if (!known || !finite(majorUnits) || !finite(pieces)) return Band.UNKNOWN;
        return classify(known, BigDecimal.valueOf(majorUnits), BigDecimal.valueOf(pieces),
                finite(reorderPointPieces) ? BigDecimal.valueOf(reorderPointPieces) : null,
                BigDecimal.valueOf(lowThresholdMajorUnits));
    }

    /** Exact decimal classification for SQL DECIMAL-backed stock values. */
    public static Band classify(boolean known, BigDecimal majorUnits, BigDecimal pieces,
                                BigDecimal reorderPointPieces, BigDecimal lowThresholdMajorUnits) {
        if (!known || majorUnits == null || pieces == null || lowThresholdMajorUnits == null)
            return Band.UNKNOWN;
        BigDecimal epsilon = BigDecimal.valueOf(EPSILON);
        if (pieces.compareTo(epsilon.negate()) < 0) return Band.NEGATIVE;
        if (pieces.compareTo(epsilon) <= 0) return Band.OUT;
        if (reorderPointPieces != null && reorderPointPieces.compareTo(epsilon) > 0
                && pieces.compareTo(reorderPointPieces.add(epsilon)) <= 0) return Band.REORDER;
        if (majorUnits.compareTo(lowThresholdMajorUnits.add(epsilon)) <= 0) return Band.LOW;
        return Band.NORMAL;
    }

    /** Mirrors the active flag values used by MasterQueries.boolTrue. */
    public static boolean isActive(String value) {
        if (value == null) return false;
        String normalized = value.trim().toUpperCase(java.util.Locale.ROOT);
        return "T".equals(normalized) || "TRUE".equals(normalized) || "Y".equals(normalized)
                || "YES".equals(normalized) || "1".equals(normalized);
    }

    public static String label(Band band) {
        if (band == null) return "نامشخص";
        switch (band) {
            case NEGATIVE: return "کسری موجودی";
            case OUT: return "ناموجود";
            case REORDER: return "نقطه سفارش";
            case LOW: return "موجودی کم";
            case NORMAL: return "موجود";
            case UNKNOWN:
            default: return "نامشخص";
        }
    }

    private static boolean finite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }
}
