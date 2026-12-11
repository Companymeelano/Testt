package ir.meelano.salesmanager;

import org.junit.Test;
import java.lang.reflect.Proxy;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import static org.junit.Assert.*;

public class ManagerDecisionRepositoryTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }
    private ManagerDecisionRepository repo(byte[] hash, String header, String items, List<String> events) {
        return new ManagerDecisionRepository(() -> {
            boolean[] first = {true}; boolean[] decision = {false};
            ResultSet rows = proxy(ResultSet.class, (p, m, a) -> {
                switch (m.getName()) {
                    case "next": boolean value = first[0]; first[0] = false; return value;
                    case "getBytes": return hash;
                    case "getString": return "header_xml".equals(a[0]) ? header : items;
                    case "getBoolean": return decision[0];
                    case "wasNull": return false;
                    case "close": events.add("rows closed"); return null;
                    default: throw new AssertionError(m.getName());
                }
            });
            CallableStatement st = proxy(CallableStatement.class, (p, m, a) -> {
                switch (m.getName()) {
                    case "setLong": events.add("id=" + a[1]); return null;
                    case "setString": events.add("string=" + a[1]); return null;
                    case "setBytes": events.add("hash=" + ((byte[])a[1]).length); return null;
                    case "setQueryTimeout": assertEquals(30, a[0]); return null;
                    case "executeQuery": return rows;
                    case "close": events.add("statement closed"); return null;
                    default: throw new AssertionError(m.getName());
                }
            });
            return proxy(Connection.class, (p, m, a) -> {
                if (m.getName().equals("prepareCall")) { events.add((String)a[0]); decision[0] = ((String)a[0]).contains("decide_prefactor"); return st; }
                if (m.getName().equals("close")) { events.add("connection closed"); return null; }
                throw new AssertionError(m.getName());
            });
        });
    }
    @Test public void reviewRetainsFullSnapshotAndDefensiveHash() throws Exception {
        List<String> events = new ArrayList<>(); byte[] input = new byte[32]; input[0] = 7;
        ManagerDecisionRepository.Review review = repo(input, "<header />", "<items />", events).review(17);
        input[0] = 9; byte[] copy = review.hashCopy(); copy[1] = 8;
        assertEquals(7, review.hashCopy()[0]); assertEquals(0, review.hashCopy()[1]); assertEquals("<items />", review.itemsXml);
        assertEquals("{call meelano_sales_manager.review_prefactor_draft(?)}", events.get(0));
        assertEquals("rows closed", events.get(2)); assertEquals("statement closed", events.get(3)); assertEquals("connection closed", events.get(4));
    }
    @Test public void submitsExactReviewedIdAndHash() throws Exception {
        List<String> events = new ArrayList<>(); ManagerDecisionRepository r = repo(new byte[32], "<h/>", "<i/>", events);
        ManagerDecisionRepository.Review review = r.review(23); events.clear();
        assertTrue(r.submit(UUID.randomUUID(), review, ManagerDecisionRepository.Decision.REVISION, "اصلاح"));
        assertEquals("{call meelano_sales_manager.decide_prefactor_draft(?,?,?,?,?)}", events.get(0));
        assertTrue(events.contains("id=23")); assertTrue(events.contains("hash=32")); assertTrue(events.contains("string=needs_revision"));
    }
    @Test public void invalidReviewAndIncompleteSnapshotsFailClosed() throws Exception {
        ManagerDecisionRepository bad = repo(new byte[31], "<h/>", "<i/>", new ArrayList<>());
        assertThrows(IllegalArgumentException.class, () -> bad.review(0));
        assertThrows(SQLException.class, () -> bad.review(2));
        assertThrows(SQLException.class, () -> repo(new byte[32], "", "<i/>", new ArrayList<>()).review(2));
        char[] chars = new char[ManagerDecisionRepository.MAX_XML_CHARS + 1]; Arrays.fill(chars, 'x');
        assertThrows(SQLException.class, () -> repo(new byte[32], new String(chars), "<i/>", new ArrayList<>()).review(2));
    }
    @Test public void rejectsMissingOrOversizedNotesBeforeOpeningConnection() throws Exception {
        List<String> events = new ArrayList<>(); ManagerDecisionRepository r = repo(new byte[32], "<h/>", "<i/>", events);
        ManagerDecisionRepository.Review review = r.review(1); events.clear();
        assertThrows(IllegalArgumentException.class, () -> r.submit(UUID.randomUUID(), review, ManagerDecisionRepository.Decision.REJECT, " \u2003"));
        char[] chars = new char[701]; Arrays.fill(chars, 'x');
        assertThrows(IllegalArgumentException.class, () -> r.submit(UUID.randomUUID(), review, ManagerDecisionRepository.Decision.APPROVE, new String(chars)));
        assertTrue(events.isEmpty());
    }
    @Test public void requestCheckIsNotAClaimOfFailureAndUsesIdenticalPayload() throws Exception {
        List<String> events = new ArrayList<>(); ManagerDecisionRepository r = repo(new byte[32], "<h/>", "<i/>", events);
        ManagerDecisionRepository.Review review = r.review(23); events.clear(); UUID id = UUID.randomUUID();
        assertEquals(ManagerDecisionRepository.RequestStatus.NOT_FOUND_AT_CHECK,
                r.checkRequest(id, review, ManagerDecisionRepository.Decision.REVISION, "اصلاح"));
        assertEquals("{call meelano_sales_manager.check_decision_request_draft(?,?,?,?,?)}", events.get(0));
        assertTrue(events.contains("string=" + id)); assertTrue(events.contains("id=23"));
        assertTrue(events.contains("hash=32")); assertTrue(events.contains("string=needs_revision"));
        events.clear();
        assertThrows(IllegalArgumentException.class, () -> r.checkRequest(id, review, ManagerDecisionRepository.Decision.REJECT, " "));
        assertTrue(events.isEmpty());
    }
    @Test public void pendingRecoveryRequiresSameTargetBeforeOpeningConnection() throws Exception {
        List<String> events = new ArrayList<>(); ManagerDecisionRepository repo = repo(new byte[32], "<h/>", "<i/>", events);
        ManagerDecisionRepository.Review review = repo.review(41); events.clear(); UUID request = UUID.randomUUID();
        PendingDecision pending = PendingDecision.fromReview(request, review, ManagerDecisionRepository.Decision.REVISION,
                "اصلاح", "sql.test", 1433, "sales", "manager");
        assertThrows(IllegalArgumentException.class, () -> repo.submitPending(pending, "other", 1433, "sales", "manager"));
        assertThrows(IllegalArgumentException.class, () -> repo.checkPending(pending, "sql.test", 1433, "other", "manager"));
        assertTrue(events.isEmpty());
        assertEquals(ManagerDecisionRepository.RequestStatus.NOT_FOUND_AT_CHECK,
                repo.checkPending(pending, "sql.test", 1433, "sales", "manager"));
        assertTrue(events.contains("string=" + request)); assertTrue(events.contains("id=41"));
        assertTrue(events.contains("string=اصلاح")); events.clear();
        assertTrue(repo.submitPending(pending, "sql.test", 1433, "sales", "manager"));
        assertEquals("{call meelano_sales_manager.decide_prefactor_draft(?,?,?,?,?)}", events.get(0));
        assertTrue(events.contains("hash=32")); assertTrue(events.contains("string=needs_revision"));
    }
}
