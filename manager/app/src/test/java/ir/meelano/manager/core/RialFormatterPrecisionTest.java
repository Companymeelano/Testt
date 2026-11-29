package ir.meelano.manager.core;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

/** Display only: integer rials must not pass through lossy floating point. */
public class RialFormatterPrecisionTest {
    @Test public void exactLongFormattingIncludingAboveDoubleIntegerPrecision() {
        for (long amount : new long[]{0L, 1L, -1L, 12345678L, 9007199254740993L, Long.MAX_VALUE, Long.MIN_VALUE}) {
            assertEquals(RialFormatter.formatGrouped(amount) + " ریال", RialFormatter.formatRial(amount));
        }
        assertEquals("۹٬۰۰۷٬۱۹۹٬۲۵۴٬۷۴۰٬۹۹۳ ریال", RialFormatter.formatRial(9007199254740993L));
    }
    @Test public void commonIntegerDisplaysMatchFormerDoublePath() {
        for (long amount : new long[]{0L, -1234L, 100L, 12345678L, 1000000000000L}) {
            assertEquals(RialFormatter.formatRial((double) amount), RialFormatter.formatRial(amount));
        }
    }
}
