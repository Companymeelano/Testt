package ir.meelano.salesmanager;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/** Experimental server decision API. Only read-only review is exposed in the preview UI. */
final class ManagerDecisionRepository {
    interface ConnectionFactory { Connection open() throws Exception; }
    static final int MAX_XML_CHARS = 1_048_576;
    enum Decision {
        APPROVE("approved"), REJECT("rejected"), REVISION("needs_revision");
        final String value;
        Decision(String value) { this.value = value; }
    }
    static final class Review {
        final long id;
        private final byte[] hash;
        final String headerXml, itemsXml;
        private Review(long id, byte[] hash, String headerXml, String itemsXml) {
            this.id = id; this.hash = hash.clone(); this.headerXml = headerXml; this.itemsXml = itemsXml;
        }
        byte[] hashCopy() { return hash.clone(); }
    }
    private final ConnectionFactory factory;
    ManagerDecisionRepository(ConnectionFactory factory) { this.factory = factory; }

    Review review(long id) throws Exception {
        if (id <= 0) throw new IllegalArgumentException("Invalid prefactor id");
        try (Connection c = factory.open();
             CallableStatement st = c.prepareCall("{call meelano_sales_manager.review_prefactor_draft(?)}")) {
            st.setLong(1, id); st.setQueryTimeout(30);
            try (ResultSet r = st.executeQuery()) {
                if (!r.next()) throw new SQLException("Missing review snapshot");
                byte[] hash = r.getBytes("reviewed_hash");
                String header = r.getString("header_xml"), items = r.getString("items_xml");
                if (hash == null || hash.length != 32 || header == null || header.isEmpty() || items == null || items.isEmpty()
                        || header.length() > MAX_XML_CHARS || items.length() > MAX_XML_CHARS || r.next())
                    throw new SQLException("Invalid or incomplete review snapshot");
                return new Review(id, hash, header, items);
            }
        }
    }

    /** Returns true only when an identical request was previously committed. */
    boolean submit(UUID requestId, Review review, Decision decision, String note) throws Exception {
        String value = validate(requestId, review, decision, note);
        return call(requestId, review.id, review.hashCopy(), decision, value, false);
    }
    enum RequestStatus { APPLIED, NOT_FOUND_AT_CHECK }
    /** Absence at this check does not rule out a concurrent or later commit. */
    RequestStatus checkRequest(UUID requestId, Review review, Decision decision, String note) throws Exception {
        String value = validate(requestId, review, decision, note);
        return status(call(requestId, review.id, review.hashCopy(), decision, value, true));
    }
    /** The caller must construct the connection factory from this exact verified target. */
    boolean submitPending(PendingDecision pending, String host, int port, String database, String user) throws Exception {
        requireTarget(pending, host, port, database, user);
        return call(pending.requestId, pending.prefactorId, pending.hashCopy(), pending.decision, pending.note, false);
    }
    RequestStatus checkPending(PendingDecision pending, String host, int port, String database, String user) throws Exception {
        requireTarget(pending, host, port, database, user);
        return status(call(pending.requestId, pending.prefactorId, pending.hashCopy(), pending.decision, pending.note, true));
    }
    private static void requireTarget(PendingDecision pending, String host, int port, String database, String user) {
        if (pending == null || !pending.matchesTarget(host, port, database, user))
            throw new IllegalArgumentException("Pending request belongs to another SQL target");
    }
    private static RequestStatus status(boolean applied) { return applied ? RequestStatus.APPLIED : RequestStatus.NOT_FOUND_AT_CHECK; }
    private boolean call(UUID requestId, long id, byte[] hash, Decision decision, String note, boolean check) throws Exception {
        String procedure = check ? "{call meelano_sales_manager.check_decision_request_draft(?,?,?,?,?)}"
                : "{call meelano_sales_manager.decide_prefactor_draft(?,?,?,?,?)}";
        try (Connection c = factory.open(); CallableStatement st = c.prepareCall(procedure)) {
            st.setString(1, requestId.toString()); st.setLong(2, id); st.setBytes(3, hash);
            st.setString(4, decision.value); st.setString(5, note); st.setQueryTimeout(30);
            try (ResultSet r = st.executeQuery()) {
                if (!r.next()) throw new SQLException("Missing decision result");
                boolean result = r.getBoolean(check ? "applied" : "already_applied");
                if (r.wasNull() || r.next()) throw new SQLException("Invalid decision result");
                return result;
            }
        }
    }
    private static String validate(UUID requestId, Review review, Decision decision, String note) {
        if (requestId == null || review == null || decision == null) throw new IllegalArgumentException("Invalid decision request");
        String value = note == null ? "" : note;
        if (value.length() > 700 || (decision != Decision.APPROVE && isBlank(value)))
            throw new IllegalArgumentException("A valid decision note is required");
        return value;
    }
    private static boolean isBlank(String s) {
        for (int i = 0; i < s.length();) {
            int cp = s.codePointAt(i);
            if (!Character.isWhitespace(cp) && !Character.isSpaceChar(cp)) return false;
            i += Character.charCount(cp);
        }
        return true;
    }
}
