package ir.meelano.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.sql.SQLException;

import org.junit.Test;

public class SqlConnectionConfigTest {
    @Test public void startupSetupPromptIsSuppressedForUsableProfilesAndAfterDeferral() {
        assertTrue(SqlConnectionConfig.shouldShowStartupSetupPrompt(false, false));
        assertFalse(SqlConnectionConfig.shouldShowStartupSetupPrompt(false, true));
        assertFalse(SqlConnectionConfig.shouldShowStartupSetupPrompt(true, false));
        assertFalse(SqlConnectionConfig.shouldShowStartupSetupPrompt(true, true));
    }

    @Test public void acceptsHostnamesAndIpLiteralsButRejectsJdbcUrlInjection() {
        assertTrue(SqlConnectionConfig.validHost("sql01.meelano.local"));
        assertTrue(SqlConnectionConfig.validHost("192.168.1.20"));
        assertTrue(SqlConnectionConfig.validHost("[2001:db8::12]"));
        assertFalse(SqlConnectionConfig.validHost("server;databaseName=other"));
        assertFalse(SqlConnectionConfig.validHost("host/path"));
        assertFalse(SqlConnectionConfig.validHost(""));
    }

    @Test public void validatesOptionalLanAndWanEndpointsAsOneSqlProfile() {
        assertTrue(SqlConnectionConfig.validEndpointPair("192.168.1.20", "1433",
                "sql.example.com", "5050"));
        assertTrue(SqlConnectionConfig.validEndpointPair("192.168.1.20", "", "", ""));
        assertTrue(SqlConnectionConfig.validEndpointPair("", "", "sql.example.com", "1433"));
        assertFalse(SqlConnectionConfig.validEndpointPair("", "", "", ""));
        assertFalse(SqlConnectionConfig.validEndpointPair("192.168.1.999", "1433",
                "sql.example.com", "5050"));
        assertFalse(SqlConnectionConfig.validEndpointPair("192.168.1.20", "1433",
                "sql.example.com", "65536"));
    }

    @Test public void normalizesLocalizedDigitsInServerAddress() {
        assertEquals("192.168.1.20", MeelanoServerEndpoint.cleanHost("۱۹۲.۱۶۸.۱.۲۰"));
    }

    @Test public void allowsSqlDatabaseNamesButRejectsJdbcDelimiters() {
        assertTrue(SqlConnectionConfig.validDatabase("MEELANO Main"));
        assertTrue(SqlConnectionConfig.validDatabase("فروش"));
        assertFalse(SqlConnectionConfig.validDatabase(""));
        assertFalse(SqlConnectionConfig.validDatabase("db;appName=bad"));
        assertFalse(SqlConnectionConfig.validDatabase("db/other"));
        assertFalse(SqlConnectionConfig.validDatabase("db\nother"));
    }

    @Test public void parsesDefaultAndLocalizedPortsAndRejectsOutOfRangeInput() {
        assertEquals(SqlConnectionConfig.DEFAULT_PORT, SqlConnectionConfig.parsePort(""));
        assertEquals(5050, SqlConnectionConfig.parsePort("۵۰۵۰"));
        assertEquals(1433, SqlConnectionConfig.parsePort("١٤٣٣"));
        assertTrue(SqlConnectionConfig.validPortInput(""));
        assertTrue(SqlConnectionConfig.validPortInput("65535"));
        assertFalse(SqlConnectionConfig.validPortInput("0"));
        assertFalse(SqlConnectionConfig.validPortInput("65536"));
        assertFalse(SqlConnectionConfig.validPortInput("14;33"));
    }

    @Test public void setupErrorsDoNotEchoSqlCredentials() {
        String message = SqlConnectionConfig.setupFailureMessage(
                new SQLException("Login failed for user 'private-user'; password=private-secret", "28000"), 1433);
        assertTrue(message.contains("ورود SQL رد شد"));
        assertFalse(message.contains("private-user"));
        assertFalse(message.contains("private-secret"));
    }

    @Test public void unavailableForwardedPortGetsActionableGuidance() {
        String message = SqlConnectionConfig.setupFailureMessage(
                new java.net.SocketTimeoutException("connect timed out"), 5050);
        assertTrue(message.contains("فوروارد"));
    }
}
