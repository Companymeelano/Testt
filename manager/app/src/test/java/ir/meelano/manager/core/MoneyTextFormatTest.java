package ir.meelano.manager.core;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MoneyTextFormatTest {
    @Test public void displayMoneyKeepsNegativeSignWithDigitsAndUsesSelectedUnit() {
        int old = Money.unit();
        try {
            Money.setUnit(Money.UNIT_TOMAN);
            assertEquals("\u2066−۱٬۲۵۰\u2069 تومان", Money.rialText(-12500));
            Money.setUnit(Money.UNIT_RIAL);
            assertEquals("\u2066۱۲٬۵۰۰\u2069 ریال", Money.rialText(12500));
        } finally {
            Money.setUnit(old);
        }
    }

    @Test public void zeroAndFractionalQuantitiesRemainVisibleInsideIsolates() {
        assertEquals("\u2066۰\u2069", Money.qtyText(0));
        assertEquals("\u2066−۱٬۲۳۴٫۵\u2069", Money.qtyText(-1234.5));
        assertEquals("\u2066۰٫۰۰۰۱\u2069", Money.qtyText(new java.math.BigDecimal("0.0001")));
        assertEquals("\u2066+۱٫۲۳۴۵\u2069", Money.signedQty(new java.math.BigDecimal("1.2345")));
    }

    @Test public void percentFormattingRetainsMoreThanOneDecimalPlace() {
        assertEquals("٪۱۲٫۳۴۵", Money.pct(12.345));
        assertEquals("٪−۰٫۰۰۱", Money.pct(-0.001));
    }

    @Test public void exactDecimalMoneyKeepsAllDigitsAndGroupsWithoutRounding() {
        int old = Money.unit();
        try {
            Money.setUnit(Money.UNIT_RIAL);
            assertEquals("−۱٬۲۳۴٬۵۶۷٫۸۹", Money.number(new java.math.BigDecimal("-1234567.8900")));
            java.math.BigDecimal amount = new java.math.BigDecimal("9007199254740993.50");
            assertEquals("۹٬۰۰۷٬۱۹۹٬۲۵۴٬۷۴۰٬۹۹۳٫۵ ریال", Money.rial(amount));
            assertEquals("\u2066۹٬۰۰۷٬۱۹۹٬۲۵۴٬۷۴۰٬۹۹۳٫۵\u2069 ریال", Money.rialText(amount));
            assertEquals("۱٫۲۳۴۵۶۷۸۹ میلیون ریال",
                    Money.compactMoney(new java.math.BigDecimal("1234567.8900")));

            Money.setUnit(Money.UNIT_TOMAN);
            assertEquals("۹۰۰٬۷۱۹٬۹۲۵٬۴۷۴٬۰۹۹٫۳۵ تومان", Money.rial(amount));
        } finally {
            Money.setUnit(old);
        }
    }
}
