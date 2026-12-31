package ir.meelano.manager.core;

import org.junit.Test;

import java.math.BigDecimal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WarehouseWriterPrecisionTest {
    @Test public void sqlDecimalCapacityCheckRejectsImplicitRoundingAndOverflow() {
        assertTrue(WarehouseWriter.fitsSqlDecimal(new BigDecimal("123456789012345.678"), 18, 3));
        assertTrue(WarehouseWriter.fitsSqlDecimal(new BigDecimal("1.2300"), 18, 3));
        assertTrue(WarehouseWriter.fitsSqlDecimal(BigDecimal.ZERO, 1, 1));
        assertFalse(WarehouseWriter.fitsSqlDecimal(new BigDecimal("1.0001"), 18, 3));
        assertFalse(WarehouseWriter.fitsSqlDecimal(new BigDecimal("1234567890123456.000"), 18, 3));
    }

    @Test public void exactAmountCheckHonorsMoneyAndIntegerRanges() {
        assertTrue(WarehouseWriter.fitsSqlAmount(new BigDecimal("12.3456"), "money", 19, 4));
        assertFalse(WarehouseWriter.fitsSqlAmount(new BigDecimal("12.34567"), "money", 19, 4));
        assertTrue(WarehouseWriter.fitsSqlAmount(new BigDecimal("-922337203685477.5808"), "money", 19, 4));
        assertFalse(WarehouseWriter.fitsSqlAmount(new BigDecimal("-922337203685477.5809"), "money", 19, 4));
        assertFalse(WarehouseWriter.fitsSqlAmount(new BigDecimal("214748.3648"), "smallmoney", 10, 4));
        assertTrue(WarehouseWriter.fitsSqlAmount(new BigDecimal("214748.3647"), "smallmoney", 10, 4));
        assertTrue(WarehouseWriter.fitsSqlAmount(new BigDecimal("-214748.3648"), "smallmoney", 10, 4));
        assertFalse(WarehouseWriter.fitsSqlAmount(new BigDecimal("-214748.3649"), "smallmoney", 10, 4));
        assertTrue(WarehouseWriter.fitsSqlAmount(new BigDecimal("12"), "int", 10, 0));
        assertFalse(WarehouseWriter.fitsSqlAmount(new BigDecimal("12.1"), "int", 10, 0));
        assertFalse(WarehouseWriter.fitsSqlAmount(new BigDecimal("0.1"), "float", 53, 0));
    }

    @Test public void decimalInputNormalizesPersianDigitsAndSeparatorsWithoutRounding() {
        assertEquals(new BigDecimal("1234.5"),
                WarehouseWriter.parseDecimalInput("۱٬۲۳۴٫۵"));
        assertEquals(new BigDecimal("-0.125"),
                WarehouseWriter.parseDecimalInput("-۰٫۱۲۵"));
    }

    @Test(expected = NumberFormatException.class)
    public void decimalInputRejectsMalformedValuesInsteadOfTreatingThemAsZero() {
        WarehouseWriter.parseDecimalInput("۱٫۲٫۳");
    }
}
