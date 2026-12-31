package ir.meelano.manager.ui;

import org.junit.Test;

import java.math.BigDecimal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class ChartsPointPrecisionTest {
    @Test public void bigDecimalPointKeepsExactValueApartFromCanvasDouble() {
        BigDecimal amount = new BigDecimal("9007199254740993.30");
        Charts.Point point = new Charts.Point("مبلغ دقیق", amount);

        assertEquals(amount, point.exactValue);
        assertFalse(BigDecimal.valueOf(point.value).compareTo(amount) == 0);
    }
}
