package ir.meelano.windowsinvoice;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HomeDashboardDataTest {
    @Test void overviewUsesOnlyPermittedReportsAndExplicitDailyDates() {
        var admin = HomeDashboardData.requests("admin", "1405/08/16");
        assertEquals(5, admin.size());
        assertEquals("sales_daily", admin.get(0).variantId());
        assertEquals("1405/08/16", admin.get(0).filter().fromJalali());
        assertEquals("1405/08/16", admin.get(0).filter().toJalali());
        assertEquals("1405/08/16", admin.get(1).filter().fromJalali());
        var visitor = HomeDashboardData.requests("visitor", "1405/08/16");
        assertEquals(1, visitor.size());
        assertEquals(WindowsRoleMenus.REPORTS, visitor.get(0).sectionId());
        assertTrue(WindowsRoleMenus.allows("warehouse", WindowsRoleMenus.HOME));
        assertTrue(WindowsRoleMenus.allows("accountant", WindowsRoleMenus.HOME));
        assertEquals(4, HomeDashboardData.requests("accountant", "1405/08/16").size());
        var warehouse = HomeDashboardData.requests("warehouse", "1405/08/16");
        assertEquals(2, warehouse.size());
        assertEquals(WindowsRoleMenus.STOCK_LEDGER, warehouse.get(1).sectionId());
        assertEquals("alerts", warehouse.get(1).variantId());
        assertEquals("", warehouse.get(1).filter().fromJalali());
        assertEquals(WindowsRoleMenus.PROFIT, admin.get(3).sectionId());
        assertEquals("1405/08/16", admin.get(3).filter().toJalali());
    }
}
