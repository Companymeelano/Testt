package ir.meelano.android;

import org.junit.Test;

import java.util.Collections;
import java.util.Set;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MeelanoAccessPolicyTest {
    @Test public void visitorGetsSalesAndReadOnlyProductAndCustomerTools() {
        Set<String> p = MeelanoAccessPolicy.defaultPermissions("visitor");
        assertTrue(p.contains("cart_submit"));
        assertTrue(p.contains("customer_detail"));
        assertTrue(p.contains("product_detail"));
        assertTrue(p.contains("visitor_receipt"));
        assertTrue(p.contains("assistant"));
        assertFalse(p.contains("warehouse"));
        assertFalse(p.contains("management_access"));
        assertFalse(p.contains("tax_send"));
    }

    @Test public void unifiedHomeUsesRoleWithoutChangingTheSharedEdition() {
        assertTrue("dashboard".equals(MeelanoAccessPolicy.unifiedHomePage("manager", true)));
        assertTrue("dashboard".equals(MeelanoAccessPolicy.unifiedHomePage("manager", false)));
        assertTrue("dashboard".equals(MeelanoAccessPolicy.unifiedHomePage("admin", true)));
        assertTrue("visitor_dashboard".equals(MeelanoAccessPolicy.unifiedHomePage("visitor", false)));
        assertTrue("warehouse".equals(MeelanoAccessPolicy.unifiedHomePage("warehouse", false)));
    }

    @Test public void warehouseRoleGetsWarehouseToolsButNotSalesOrManagement() {
        Set<String> p = MeelanoAccessPolicy.defaultPermissions("warehouse");
        assertTrue(p.contains("warehouse"));
        assertTrue(p.contains("products"));
        assertTrue(p.contains("showcase"));
        assertFalse(p.contains("cart_submit"));
        assertFalse(p.contains("management_access"));
    }

    @Test public void nonVisitorRolesDoNotInheritVisitorSalesPermissions() {
        assertFalse(MeelanoAccessPolicy.defaultPermissions("accountant").contains("cart_submit"));
        assertFalse(MeelanoAccessPolicy.defaultPermissions("warehouse").contains("cart_submit"));
        assertFalse(MeelanoAccessPolicy.defaultPermissions("employee").contains("visitor_receipt"));
        assertFalse(MeelanoAccessPolicy.allows("accountant", MeelanoAccessPolicy.defaultPermissions("accountant"), "cart_submit"));
        assertFalse(MeelanoAccessPolicy.allows("warehouse", MeelanoAccessPolicy.defaultPermissions("warehouse"), "visitor_receipt"));
    }

    @Test public void managerGetsOperationalDefaultsButNotAccessAdministrationOrUnrelatedModules() {
        Set<String> p = MeelanoAccessPolicy.defaultPermissions("manager");
        assertTrue(p.contains("dashboard"));
        assertTrue(p.contains("manager_approvals"));
        assertTrue(p.contains("manager_analytics"));
        assertTrue(p.contains("diagnostics"));
        assertTrue(p.contains("management_tools"));
        assertFalse(p.contains("management_access"));
        assertFalse(p.contains("server_endpoint"));
        assertFalse(p.contains("delivery_admin"));
        assertFalse(p.contains("cart_submit"));
        assertFalse(p.contains("tax_send"));
        assertFalse(p.contains("hardware_control"));
        assertFalse(p.contains("ai_settings"));
        assertFalse(MeelanoAccessPolicy.hasLegacyFullManagerGrants(p));
    }

    @Test public void unknownUsersDoNotReceiveEmployeeAttendancePrivileges() {
        Set<String> p = MeelanoAccessPolicy.defaultPermissions("user");
        assertTrue(p.contains("settings"));
        assertFalse(p.contains("attendance"));
        assertFalse(p.contains("attendance_self"));
        assertFalse(p.contains("leave_balance"));
        assertFalse(p.contains("leave_request"));
    }

    @Test public void emptyExplicitProfileIsNotMistakenForRoleInheritance() {
        String stored = MeelanoAccessPolicy.explicitPermissionCsv(Collections.emptySet());
        assertTrue(MeelanoAccessPolicy.EXPLICIT_NO_PERMISSIONS.equals(stored));
        assertTrue(MeelanoAccessPolicy.parsePermissions(stored).isEmpty());
        assertFalse(MeelanoAccessPolicy.allows("manager", MeelanoAccessPolicy.parsePermissions(stored), "dashboard"));
    }

    @Test public void legacyDefaultsRemainAvailableForSeparateFlavors() {
        Set<String> visitor = MeelanoAccessPolicy.legacyDefaultPermissions("visitor");
        assertTrue(visitor.contains("dashboard"));
        assertTrue(visitor.contains("attendance"));
        assertFalse(visitor.contains("visitor_reports"));
        Set<String> employee = MeelanoAccessPolicy.legacyDefaultPermissions("employee");
        assertTrue(employee.contains("customers"));
        assertTrue(employee.contains("products"));
        assertFalse(employee.contains("staff_pay"));
    }

    @Test public void legacyAllManagerPermissionsCanBeIdentifiedForSafeMigration() {
        assertTrue(MeelanoAccessPolicy.hasLegacyFullManagerGrants(MeelanoAccessPolicy.legacyFullManagerPermissions()));
        assertFalse(MeelanoAccessPolicy.hasLegacyFullManagerGrants(MeelanoAccessPolicy.defaultPermissions("manager")));
    }

    @Test public void managerRoutesUseDedicatedPermissionsAndRemainRoleAware() {
        assertTrue("management_tools".equals(MeelanoAccessPolicy.permissionForPage("manager_more")));
        assertTrue("manager_approvals".equals(MeelanoAccessPolicy.permissionForPage("manager_approvals")));
        assertTrue("manager_analytics".equals(MeelanoAccessPolicy.permissionForPage("mgr_credit")));
        assertTrue("staff_delivery".equals(MeelanoAccessPolicy.permissionForPage("staff_delivery_detail")));
        assertTrue("management_access".equals(MeelanoAccessPolicy.permissionForPage("management")));
        assertTrue("connection_health".equals(MeelanoAccessPolicy.permissionForPage("health")));
        assertTrue("diagnostics".equals(MeelanoAccessPolicy.permissionForPage("diagnostics")));
        assertTrue(MeelanoAccessPolicy.defaultPermissions("manager")
                .contains(MeelanoAccessPolicy.permissionForPage("diagnostics")));
        assertTrue(MeelanoAccessPolicy.isManagementRole("manager"));
        assertFalse(MeelanoAccessPolicy.isManagementRole("accountant"));
        assertTrue("staff_delivery".equals(MeelanoAccessPolicy.unifiedHomePage("driver", false)));
    }

    @Test public void explicitGrantsAreScopedAndAdminRolesRemainPrivileged() {
        assertTrue(MeelanoAccessPolicy.allows("visitor", Set.of("visitor_receipt"), "visitor_receipt"));
        assertFalse(MeelanoAccessPolicy.allows("visitor", Set.of("visitor_receipt"), "management_access"));
        assertTrue(MeelanoAccessPolicy.allows("admin", Set.of(), "management_access"));
        assertTrue(MeelanoAccessPolicy.allows("manager", Set.of("warehouse"), "warehouse"));
        assertTrue(MeelanoAccessPolicy.allows("manager", Set.of("production"), "production"));
        assertFalse(MeelanoAccessPolicy.allows("manager", Set.of("warehouse"), "management_access"));
        assertFalse(MeelanoAccessPolicy.allows("manager", MeelanoAccessPolicy.defaultPermissions("manager"), "server_endpoint"));
        assertTrue(MeelanoAccessPolicy.allows("manager", Set.of("server_endpoint"), "server_endpoint"));
        assertTrue(MeelanoAccessPolicy.allows("admin", Set.of(), "server_endpoint"));
        assertFalse(MeelanoAccessPolicy.allows("manager", Set.of(), "warehouse"));
    }

    @Test public void unknownAtiranIdentityDoesNotBecomeAdminByName() {
        assertTrue("visitor".equals(MeelanoAccessPolicy.fallbackRole(true)));
        assertTrue("user".equals(MeelanoAccessPolicy.fallbackRole(false)));
        assertFalse(MeelanoAccessPolicy.allows(MeelanoAccessPolicy.fallbackRole(false), Set.of(), "management_access"));
    }

    @Test public void visitorFacingRolesFailClosedWithoutAnAuthenticatedVisitorScope() {
        assertTrue(MeelanoAccessPolicy.requiresVisitorScope("visitor"));
        assertTrue(MeelanoAccessPolicy.requiresVisitorScope("senior"));
        assertTrue(MeelanoAccessPolicy.requiresVisitorScope("sales_employee"));
        assertTrue(MeelanoAccessPolicy.requiresVisitorScope("distributor"));
        assertTrue(MeelanoAccessPolicy.requiresVisitorScope("driver"));
        assertFalse(MeelanoAccessPolicy.requiresVisitorScope("manager"));
        assertFalse(MeelanoAccessPolicy.requiresVisitorScope("accountant"));
        assertFalse(MeelanoAccessPolicy.requiresVisitorScope("user"));
    }

    @Test public void privilegedRolesRequireWholeRoleNameNotSubstring() {
        assertTrue("admin".equals(MeelanoAccessPolicy.canonicalRole("System Administrator")));
        assertTrue("manager".equals(MeelanoAccessPolicy.canonicalRole("مدیر فروش")));
        assertTrue("user".equals(MeelanoAccessPolicy.canonicalRole("non-admin")));
        assertTrue("user".equals(MeelanoAccessPolicy.canonicalRole("assistant manager")));
        assertFalse(MeelanoAccessPolicy.allows("assistant manager", Set.of(), "cart_submit"));
    }
}
