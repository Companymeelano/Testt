package ir.meelano.windowsinvoice;

import ir.meelano.windowsinvoice.sections.SectionModels.SectionFilter;
import ir.meelano.windowsinvoice.sections.SectionModels.SectionRequest;
import java.util.ArrayList;
import java.util.List;

/** Read-only dashboard requests. Daily reports always use an explicit inclusive date. */
public final class HomeDashboardData {
    private HomeDashboardData() { }

    public static List<SectionRequest> requests(String role, String today) {
        List<SectionRequest> requests = new ArrayList<>();
        SectionFilter daily = new SectionFilter("", "", today, today, null, 0, 0, 200);
        if (WindowsRoleMenus.allows(role, WindowsRoleMenus.REPORTS))
            requests.add(new SectionRequest(WindowsRoleMenus.REPORTS, "sales_daily", role, daily));
        if (WindowsRoleMenus.allows(role, WindowsRoleMenus.CASH))
            requests.add(new SectionRequest(WindowsRoleMenus.CASH, "daily", role, daily));
        if (WindowsRoleMenus.allows(role, WindowsRoleMenus.CHEQUES))
            requests.add(new SectionRequest(WindowsRoleMenus.CHEQUES, "due", role, SectionFilter.defaults()));
        if (WindowsRoleMenus.allows(role, WindowsRoleMenus.PROFIT))
            requests.add(new SectionRequest(WindowsRoleMenus.PROFIT, "daily", role, daily));
        if (WindowsRoleMenus.allows(role, WindowsRoleMenus.STOCK_LEDGER))
            requests.add(new SectionRequest(WindowsRoleMenus.STOCK_LEDGER, "alerts", role, SectionFilter.defaults()));
        if (WindowsRoleMenus.allows(role, WindowsRoleMenus.PRODUCTION))
            requests.add(new SectionRequest(WindowsRoleMenus.PRODUCTION, "documents", role, daily));
        return List.copyOf(requests);
    }
}
