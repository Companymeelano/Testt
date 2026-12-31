package ir.meelano.manager.core;

import org.junit.Test;

import java.math.BigDecimal;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WarehouseCountMathTest {
    @Test public void toleranceBoundaryMatchesSummaryAndDetailVarianceRules() {
        assertFalse(WarehouseCountMath.hasVariance(new BigDecimal("0.0009")));
        assertFalse(WarehouseCountMath.hasVariance(new BigDecimal("0.001")));
        assertFalse(WarehouseCountMath.hasVariance(new BigDecimal("-0.001")));
        assertTrue(WarehouseCountMath.hasVariance(new BigDecimal("0.0011")));
        assertTrue(WarehouseCountMath.hasVariance(new BigDecimal("-0.0011")));
    }
}
