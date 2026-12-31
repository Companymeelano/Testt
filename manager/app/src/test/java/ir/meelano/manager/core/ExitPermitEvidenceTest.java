package ir.meelano.manager.core;

import ir.meelano.manager.data.Row;
import org.junit.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public final class ExitPermitEvidenceTest {
    @Test public void deliveryEvidenceHasFourExplicitStatesAndDoesNotInferPhysicalDelivery() {
        assertEquals(ExitPermitEvidence.DELIVERY_CONFIRMED,
                ExitPermitEvidence.deliveryState(true, 1L, false, 7L, 7L));
        assertEquals(ExitPermitEvidence.DELIVERY_UNREGISTERED,
                ExitPermitEvidence.deliveryState(true, null, false, 7L, null));
        assertEquals(ExitPermitEvidence.DELIVERY_UNKNOWN,
                ExitPermitEvidence.deliveryState(false, null, false, 7L, null));
        assertEquals(ExitPermitEvidence.DELIVERY_UNKNOWN,
                ExitPermitEvidence.deliveryState(true, 1L, false, 7L, null));
        assertEquals(ExitPermitEvidence.DELIVERY_CONFLICT,
                ExitPermitEvidence.deliveryState(true, 2L, false, 7L, 7L));
        assertEquals(ExitPermitEvidence.DELIVERY_CONFLICT,
                ExitPermitEvidence.deliveryState(true, 1L, false, 7L, 9L));
        assertEquals("ثبت‌نشده", ExitPermitEvidence.deliveryLabel(ExitPermitEvidence.DELIVERY_UNREGISTERED));
        assertEquals("نامشخص", ExitPermitEvidence.deliveryLabel(ExitPermitEvidence.DELIVERY_UNKNOWN));
    }

    @Test public void plannedAndRecordedDistributorComparisonKeepsMissingAndConflictSeparate() {
        assertEquals(ExitPermitEvidence.DISTRIBUTOR_MATCH,
                ExitPermitEvidence.distributorComparison(true, 1L, false, 7L, 7L));
        assertEquals(ExitPermitEvidence.DISTRIBUTOR_MISMATCH,
                ExitPermitEvidence.distributorComparison(true, 1L, false, 7L, 8L));
        assertEquals(ExitPermitEvidence.DISTRIBUTOR_UNKNOWN,
                ExitPermitEvidence.distributorComparison(true, 1L, false, null, 8L));
        assertEquals(ExitPermitEvidence.DISTRIBUTOR_UNREGISTERED,
                ExitPermitEvidence.distributorComparison(true, null, false, 7L, null));
        assertEquals(ExitPermitEvidence.DISTRIBUTOR_CONFLICT,
                ExitPermitEvidence.distributorComparison(true, 3L, true, 7L, 7L));
    }

    @Test public void exactAmountsPreserveZeroMissingAndTheSumOfInvoiceRows() {
        List<Row> invoices = new ArrayList<>();
        Row zero = new Row();
        zero.put("allAmount", new BigDecimal("0.0000"));
        invoices.add(zero);
        Row amount = new Row();
        amount.put("allAmount", new BigDecimal("9007199254740993.5000"));
        invoices.add(amount);
        invoices.add(new Row());

        assertEquals(new BigDecimal("9007199254740993.5000"),
                ExitPermitEvidence.sumPresent(invoices, "allAmount"));
        assertEquals(1L, ExitPermitEvidence.countMissing(invoices, "allAmount"));
        assertEquals(new BigDecimal("0.0000"), zero.bd("allAmount"));
        assertNull(invoices.get(2).bd("allAmount"));
        assertFalse("a recorded zero is present rather than missing", ExitPermitEvidence.hasAmountIssue(
                amountPair(new BigDecimal("0.0000"), new BigDecimal("0.0000"))));
    }

    @Test public void exactSummaryAndDisplayNeverRoundThroughDouble() {
        int previous = Money.unit();
        try {
            Money.setUnit(Money.UNIT_RIAL);
            assertEquals("\u2066۹٬۰۰۷٬۱۹۹٬۲۵۴٬۷۴۰٬۹۹۳٫۵\u2069 ریال",
                    Money.rialExact(new BigDecimal("9007199254740993.50")));
            assertEquals("\u2066۰\u2069 ریال", Money.rialExact(BigDecimal.ZERO));
            assertEquals("ثبت نشده", Money.rialExact(null));
            Money.setUnit(Money.UNIT_TOMAN);
            assertEquals("\u2066۹۰۰٬۷۱۹٬۹۲۵٬۴۷۴٬۰۹۹٫۳۵\u2069 تومان",
                    Money.rialExact(new BigDecimal("9007199254740993.50")));
        } finally {
            Money.setUnit(previous);
        }
    }

    @Test public void queueFiltersMatchSummaryAndInvoiceEvidence() {
        Row summary = new Row();
        summary.put("invoiceCount", 2L);
        summary.put("deliveryUnregisteredCount", 1L);
        assertTrue(ExitPermitEvidence.matchesFilter(summary, ExitPermitEvidence.FILTER_UNREGISTERED));
        assertFalse(ExitPermitEvidence.matchesFilter(summary, ExitPermitEvidence.FILTER_FIELDS));

        Row invoice = new Row();
        invoice.put("deliveryStateCode", ExitPermitEvidence.DELIVERY_UNKNOWN);
        invoice.put("distributorComparisonCode", ExitPermitEvidence.DISTRIBUTOR_UNKNOWN);
        assertTrue(ExitPermitEvidence.matchesFilter(invoice, ExitPermitEvidence.FILTER_UNKNOWN));
    }

    private static Row amountPair(BigDecimal all, BigDecimal allFel) {
        Row row = new Row();
        row.put("allAmount", all);
        row.put("allFelAmount", allFel);
        row.put("allDelta", all.subtract(allFel));
        return row;
    }
}
