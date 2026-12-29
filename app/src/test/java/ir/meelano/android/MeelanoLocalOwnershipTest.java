package ir.meelano.android;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MeelanoLocalOwnershipTest {
    private String namespace(String database, String username, Integer userId, Integer visitorId,
                             String role, String permissions) {
        return MeelanoLocalOwnership.namespace("ir.meelano.visitor", database, username,
                userId, visitorId, role, permissions);
    }

    @Test public void namespaceIsStableForTheSameIdentity() {
        assertEquals(namespace("server|1433|atiran", "SalesUser", 17, 42, "visitor", "cart"),
                namespace("server|1433|atiran", "salesuser", 17, 42, "visitor", "cart"));
    }

    @Test public void namespaceSeparatesAccountsAndDatabases() {
        String base = namespace("server|1433|atiran", "salesuser", 17, 42, "visitor", "cart");
        assertNotEquals(base, namespace("server|1433|atiran", "otheruser", 17, 42, "visitor", "cart"));
        assertNotEquals(base, namespace("server|1433|otherdb", "salesuser", 17, 42, "visitor", "cart"));
        assertNotEquals(base, namespace("server|1433|atiran", "salesuser", 18, 42, "visitor", "cart"));
        assertNotEquals(base, namespace("server|1433|atiran", "salesuser", 17, 43, "visitor", "cart"));
    }

    @Test public void namespaceChangesWhenRoleOrGrantsChange() {
        String base = namespace("server|1433|atiran", "salesuser", 17, 42, "visitor", "cart");
        assertNotEquals(base, namespace("server|1433|atiran", "salesuser", 17, 42, "manager", "cart"));
        assertNotEquals(base, namespace("server|1433|atiran", "salesuser", 17, 42, "visitor", "cart,customers"));
    }

    @Test public void ownerGuardFailsClosedOnMissingOrChangedIdentity() {
        assertTrue(MeelanoLocalOwnership.matchesOwner("owner-a", "owner-a"));
        assertFalse(MeelanoLocalOwnership.matchesOwner("owner-a", "owner-b"));
        assertFalse(MeelanoLocalOwnership.matchesOwner("owner-a", null));
        assertFalse(MeelanoLocalOwnership.matchesOwner(null, "owner-a"));
        assertFalse(MeelanoLocalOwnership.matchesOwner("", ""));
    }
}
