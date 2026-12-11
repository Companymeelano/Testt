package ir.meelano.salesmanager;

import org.junit.Test;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

public class SummaryCsvTest {
    @Test public void exportsExactDecimalWithExplicitScopeAndBom() {
        ManagerSummaryRepository.Summary s = new ManagerSummaryRepository.Summary(3, 2, new BigDecimal("123456789012345.6700"));
        String csv = new String(SummaryCsv.encode(s), StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFF")); assertTrue(csv.contains("فروش قطعی نیست")); assertTrue(csv.contains("همه وضعیت‌ها شامل پیش‌نویس"));
        assertTrue(csv.contains("تعداد مبالغ مشخص,2\r\n")); assertTrue(csv.contains("جمع مبالغ مشخص,123456789012345.6700\r\n"));
    }
    @Test public void nullAmountIsBlankNotZero() {
        String csv = new String(SummaryCsv.encode(new ManagerSummaryRepository.Summary(4, 0, null)), StandardCharsets.UTF_8);
        assertTrue(csv.contains("جمع مبالغ مشخص,\r\n")); assertFalse(csv.contains("جمع مبالغ مشخص,0\r\n"));
    }
    @Test public void inconsistentDataIsNotExported() {
        assertThrows(IllegalArgumentException.class, () -> SummaryCsv.encode(new ManagerSummaryRepository.Summary(2, 3, BigDecimal.ONE)));
        assertThrows(IllegalArgumentException.class, () -> SummaryCsv.encode(new ManagerSummaryRepository.Summary(2, 1, null)));
        assertThrows(IllegalArgumentException.class, () -> SummaryCsv.encode(null));
    }
}
