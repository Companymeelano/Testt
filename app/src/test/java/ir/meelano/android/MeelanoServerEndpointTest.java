package ir.meelano.android;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MeelanoServerEndpointTest {
    @Test public void emptyOverridesUseTheConfiguredDefault() {
        assertTrue(MeelanoServerEndpoint.validHostOverride("  "));
        assertTrue(MeelanoServerEndpoint.validPortOverride(""));
        assertEquals(MeelanoServerEndpoint.DEFAULT_PORT, MeelanoServerEndpoint.parsePort(""));
    }

    @Test public void hostnamesAndIpLiteralsAreAcceptedButJdbcInjectionIsRejected() {
        assertTrue(MeelanoServerEndpoint.validHost("sql01.example.local"));
        assertTrue(MeelanoServerEndpoint.validHost("192.0.2.10"));
        assertTrue(MeelanoServerEndpoint.validHost("[2001:db8::1]"));
        assertTrue(MeelanoServerEndpoint.validHost("fe80::1%wlan0"));
        assertTrue(MeelanoServerEndpoint.validHost("::ffff:192.0.2.10"));
        assertFalse(MeelanoServerEndpoint.validHost("db host"));
        assertFalse(MeelanoServerEndpoint.validHost("[sql01.example.local]"));
        assertFalse(MeelanoServerEndpoint.validHost("999.0.2.10"));
        assertFalse(MeelanoServerEndpoint.validHost("server;databaseName=other"));
        assertFalse(MeelanoServerEndpoint.validHost("server/path"));
        assertFalse(MeelanoServerEndpoint.validHost("server:1433"));
        assertFalse(MeelanoServerEndpoint.validHost("1234:5678"));
        assertFalse(MeelanoServerEndpoint.validHost("1:::2"));
        assertFalse(MeelanoServerEndpoint.validHost("1:2:3:4:5:6:7:8::"));
        assertFalse(MeelanoServerEndpoint.validHost("::ffff:999.0.2.1"));
    }

    @Test public void bracketedIpv6IsFormattedForSocketAndJtdsConsumers() {
        assertEquals("2001:db8::1", MeelanoServerEndpoint.socketHost("[2001:db8::1]"));
        assertEquals("[2001:db8::1]", MeelanoServerEndpoint.jdbcHost("[2001:db8::1]"));
        assertEquals("sql01.example.local", MeelanoServerEndpoint.jdbcHost("sql01.example.local"));
    }

    @Test public void portsAreRangeCheckedAndPersianDigitsAreNormalized() {
        assertTrue(MeelanoServerEndpoint.validPortOverride("1"));
        assertTrue(MeelanoServerEndpoint.validPortOverride("65535"));
        assertTrue(MeelanoServerEndpoint.validPortOverride("۱۴۳۳"));
        assertTrue(MeelanoServerEndpoint.validPortOverride("١٤٣٣"));
        assertFalse(MeelanoServerEndpoint.validPortOverride("0"));
        assertFalse(MeelanoServerEndpoint.validPortOverride("65536"));
        assertFalse(MeelanoServerEndpoint.validPortOverride("+1433"));
        assertFalse(MeelanoServerEndpoint.validPortOverride("abc"));
        assertEquals(1433, MeelanoServerEndpoint.parsePort("۱۴۳۳"));
    }
}
