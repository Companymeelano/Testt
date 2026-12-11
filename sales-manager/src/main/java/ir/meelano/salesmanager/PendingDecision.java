package ir.meelano.salesmanager;

import java.util.UUID;

/** An immutable request. A matching target is necessary, not proof of server identity. */
final class PendingDecision {
    final UUID requestId;
    final long prefactorId;
    final ManagerDecisionRepository.Decision decision;
    final String note, host, database, user;
    final int port;
    private final byte[] reviewedHash;

    PendingDecision(UUID requestId, long prefactorId, byte[] hash,
                    ManagerDecisionRepository.Decision decision, String note,
                    String host, int port, String database, String user) {
        if (requestId == null || prefactorId <= 0 || hash == null || hash.length != 32 || decision == null
                || note == null || note.length() > 700 || (decision != ManagerDecisionRepository.Decision.APPROVE && blank(note))
                || !valid(host, 253) || port < 1 || port > 65535 || !valid(database, 128) || !valid(user, 256))
            throw new IllegalArgumentException("Invalid pending decision");
        this.requestId = requestId; this.prefactorId = prefactorId; this.reviewedHash = hash.clone();
        this.decision = decision; this.note = note; this.host = host; this.port = port; this.database = database; this.user = user;
    }
    static PendingDecision fromReview(UUID requestId, ManagerDecisionRepository.Review review,
                                      ManagerDecisionRepository.Decision decision, String note,
                                      String host, int port, String database, String user) {
        if (review == null) throw new IllegalArgumentException("Missing review");
        return new PendingDecision(requestId, review.id, review.hashCopy(), decision, note == null ? "" : note,
                host, port, database, user);
    }
    byte[] hashCopy() { return reviewedHash.clone(); }
    boolean matchesTarget(String host, int port, String database, String user) {
        return this.port == port && this.host.equals(host) && this.database.equals(database) && this.user.equals(user);
    }
    private static boolean valid(String value, int max) { return value != null && !value.isEmpty() && value.length() <= max; }
    private static boolean blank(String value) {
        for (int i = 0; i < value.length();) {
            int cp = value.codePointAt(i);
            if (!Character.isWhitespace(cp) && !Character.isSpaceChar(cp)) return false;
            i += Character.charCount(cp);
        }
        return true;
    }
}
