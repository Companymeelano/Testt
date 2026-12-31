package ir.meelano.manager.core;

import java.math.BigDecimal;

/**
 * A conservative check that compares a booked receipt/payment total with its four
 * classified components. It never invents missing components: callers must pass
 * {@code available=false} unless the live Atiran schema can provide a complete split.
 */
public final class MoneyBreakdown {
    /** Half a Rial accommodates binary/SQL decimal conversion noise without hiding real gaps. */
    public static final double TOLERANCE = 0.5d;
    private static final BigDecimal TOLERANCE_EXACT = new BigDecimal("0.5");

    public final boolean available;
    public final double bookedTotal;
    public final double componentTotal;
    /** Positive means the booked total exceeds the classified components. */
    public final double unexplained;
    public final BigDecimal bookedTotalExact;
    public final BigDecimal componentTotalExact;
    public final BigDecimal unexplainedExact;

    private MoneyBreakdown(boolean available, BigDecimal bookedTotal,
            BigDecimal componentTotal, BigDecimal unexplained) {
        this.available = available;
        this.bookedTotalExact = bookedTotal;
        this.componentTotalExact = available ? componentTotal : null;
        this.unexplainedExact = available ? unexplained : null;
        this.bookedTotal = bookedTotal == null ? Double.NaN : bookedTotal.doubleValue();
        this.componentTotal = available && componentTotal != null
                ? componentTotal.doubleValue() : Double.NaN;
        this.unexplained = available && unexplained != null
                ? unexplained.doubleValue() : Double.NaN;
    }

    public static MoneyBreakdown calculate(boolean available, double bookedTotal,
            double cash, double card, double transfer, double cheque) {
        if (!finite(bookedTotal)) return new MoneyBreakdown(false, null, null, null);
        BigDecimal booked = BigDecimal.valueOf(bookedTotal);
        if (!available || !finite(cash) || !finite(card) || !finite(transfer) || !finite(cheque))
            return new MoneyBreakdown(false, booked, null, null);
        return calculate(true, booked, BigDecimal.valueOf(cash), BigDecimal.valueOf(card),
                BigDecimal.valueOf(transfer), BigDecimal.valueOf(cheque));
    }

    /** Exact counterpart for SQL DECIMAL-backed receipt/payment values. */
    public static MoneyBreakdown calculate(boolean available, BigDecimal bookedTotal,
            BigDecimal cash, BigDecimal card, BigDecimal transfer, BigDecimal cheque) {
        if (!available || bookedTotal == null || cash == null || card == null
                || transfer == null || cheque == null)
            return new MoneyBreakdown(false, bookedTotal, null, null);
        BigDecimal components = cash.add(card).add(transfer).add(cheque);
        return new MoneyBreakdown(true, bookedTotal, components, bookedTotal.subtract(components));
    }

    public boolean matches() {
        return available && unexplainedExact != null
                && unexplainedExact.abs().compareTo(TOLERANCE_EXACT) <= 0;
    }

    private static boolean finite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }
}
