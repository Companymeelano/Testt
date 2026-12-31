package ir.meelano.manager.core;

import org.junit.Test;

import java.math.BigDecimal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class FaNumTest {
    @Test public void parsesPersianAndArabicFractionDigitsExactly() {
        assertEquals(new BigDecimal("1.2345"), FaNum.parseExact("تعداد ۱٫۲۳۴۵"));
        assertEquals(new BigDecimal("12.05"), FaNum.parseExact("١٢٫٠٥"));
    }

    @Test public void preservesWordParsingAndKeepsLegacyDoubleEntryPoint() {
        assertEquals(new BigDecimal("150"), FaNum.parseExact("صد و پنجاه"));
        assertEquals(Double.valueOf(12.5), FaNum.parse("۱۲٫۵"));
        assertNull(FaNum.parseExact("عدد نامشخص"));
    }
}
