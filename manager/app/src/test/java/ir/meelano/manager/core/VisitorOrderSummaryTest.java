package ir.meelano.manager.core;

import org.junit.Test;
import java.math.BigDecimal;
import static org.junit.Assert.*;

public class VisitorOrderSummaryTest {
    @Test public void groupsVisitorsWithoutLosingDecimalPrecision() {
        VisitorOrderSummary s = new VisitorOrderSummary();
        s.add("1", "ali", new BigDecimal("9007199254740993.25"));
        s.add("1", "ali", new BigDecimal("0.75"));
        s.add("2", "sara", new BigDecimal("100.00"));
        assertEquals(new BigDecimal("9007199254741094.00"), s.all.total);
        assertEquals(3, s.all.count);
        assertEquals(2, s.groups().get("ali • کد 1").count);
        assertEquals(2, s.groups().size());
    }
    @Test public void missingAmountIsNotPresentedAsZero() {
        VisitorOrderSummary s = new VisitorOrderSummary();
        s.add("", "", null);
        assertEquals(1, s.all.missingAmounts);
        assertEquals(1, s.groups().get("ویزیتور نامشخص").missingAmounts);
    }
}
