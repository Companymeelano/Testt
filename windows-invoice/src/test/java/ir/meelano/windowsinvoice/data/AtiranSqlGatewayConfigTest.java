package ir.meelano.windowsinvoice.data;

import org.junit.jupiter.api.Test;

import java.util.Map;
import ir.meelano.windowsinvoice.WindowsRoleMenus;
import ir.meelano.windowsinvoice.sections.SectionModels.SectionRequest;
import static org.junit.jupiter.api.Assertions.assertThrows;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AtiranSqlGatewayConfigTest {
    @Test void noConnectionSettingsMeansDemoModeIsAllowed() {
        assertFalse(AtiranSqlGateway.hasAnyAtiranSetting(Map.of()));
    }

    @Test void anyPartialOrWriteSettingPreventsSilentDemoFallback() {
        assertTrue(AtiranSqlGateway.hasAnyAtiranSetting(Map.of("ATIRAN_SQL_USER", "configured")));
        assertTrue(AtiranSqlGateway.hasAnyAtiranSetting(Map.of("ATIRAN_ALLOW_INVOICE_WRITES", "true")));
        assertTrue(AtiranSqlGateway.hasAnyAtiranSetting(Map.of("ATIRAN_SQL_PASSWORD", " ")));
    }

    @Test void blankNonSecretValuesDoNotCountAsConfigured() {
        assertFalse(AtiranSqlGateway.hasAnyAtiranSetting(Map.of("ATIRAN_SQL_USER", "  ")));
        assertFalse(AtiranSqlGateway.hasAnyAtiranSetting(Map.of("ATIRAN_ALLOW_INVOICE_WRITES", "")));
    }

    @Test void escapesSqlServerLikeWildcardsAndEscapeCharacter() {
        assertEquals("a\\%b\\_c\\[d\\\\e", AtiranSqlGateway.escapeLike("a%b_c[d\\e"));
    }
    @Test void signedInRoleCannotBeElevatedByReportRequestOrInvoiceCall() {
        WindowsSqlSettings.Endpoint endpoint = new WindowsSqlSettings.Endpoint(
                "lan", "192.168.1.10", 1433, "Atiran", "test", "test");
        AtiranLogin.Session warehouse = new AtiranLogin.Session("worker", "worker", "warehouse",
                AtiranRoles.WAREHOUSE, 1, 1, 0, "test").bindTo(endpoint);
        AtiranSqlGateway gateway = AtiranSqlGateway.fromProfile(endpoint, warehouse, true);
        SectionRequest forged = new SectionRequest(WindowsRoleMenus.USERS, "", AtiranRoles.ADMIN, null);
        assertThrows(IllegalArgumentException.class, () -> gateway.loadSection(forged));
        assertThrows(IllegalStateException.class, () -> gateway.submit(null));
        assertFalse(gateway.writeEnabled());
    }

    @Test void sessionIsBoundToItsAuthenticatedEndpoint() {
        WindowsSqlSettings.Endpoint first = new WindowsSqlSettings.Endpoint(
                "lan", "192.168.1.10", 1433, "Atiran", "test", "test");
        WindowsSqlSettings.Endpoint other = new WindowsSqlSettings.Endpoint(
                "wan", "192.168.1.11", 1433, "Atiran", "test", "test");
        AtiranLogin.Session signed = new AtiranLogin.Session("user", "user", "admin",
                AtiranRoles.ADMIN, 1, 1, 0, "test").bindTo(first);
        assertThrows(IllegalStateException.class, () -> AtiranSqlGateway.fromProfile(other, signed, false));
        AtiranSqlGateway.fromProfile(first, signed, false);
        assertFalse(GatewayFactory.create().live());
    }

}
