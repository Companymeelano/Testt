package ir.meelano.salesmanager;

import java.util.UUID;

/** Experimental single-process sequencing only; not wired to a production UI. */
final class DecisionRecoveryCoordinator {
    interface Store {
        void create(PendingDecision pending) throws Exception;
        PendingDecision load() throws Exception;
        void removeResolved(UUID expected) throws Exception;
    }
    interface Gateway {
        void submit(PendingDecision pending) throws Exception;
        ManagerDecisionRepository.RequestStatus check(PendingDecision pending) throws Exception;
    }
    enum Reconciliation { NO_REQUEST, APPLIED_AND_REMOVED, UNRESOLVED }
    private static final Object LOCK = new Object();
    private final Store store;
    private final Gateway gateway;
    private final String host, database, user;
    private final int port;
    DecisionRecoveryCoordinator(Store store, Gateway gateway, String host, int port, String database, String user) {
        if (store == null || gateway == null || host == null || database == null || user == null || port < 1 || port > 65535)
            throw new IllegalArgumentException("Invalid coordinator");
        this.store = store; this.gateway = gateway; this.host = host; this.port = port; this.database = database; this.user = user;
    }
    /** The caller is responsible for explicit review and confirmation before invoking this. */
    void begin(PendingDecision pending) throws Exception {
        synchronized (LOCK) {
            requireTarget(pending);
            store.create(pending); // Must complete before any network write.
            gateway.submit(pending); // An exception is ambiguous; never discard the journal here.
            store.removeResolved(pending.requestId);
        }
    }
    /** A not-found result is ambiguous and deliberately leaves the journal in place. */
    Reconciliation reconcile() throws Exception {
        synchronized (LOCK) {
            PendingDecision pending = store.load();
            if (pending == null) return Reconciliation.NO_REQUEST;
            requireTarget(pending);
            ManagerDecisionRepository.RequestStatus status = gateway.check(pending);
            if (status == ManagerDecisionRepository.RequestStatus.APPLIED) {
                store.removeResolved(pending.requestId);
                return Reconciliation.APPLIED_AND_REMOVED;
            }
            if (status != ManagerDecisionRepository.RequestStatus.NOT_FOUND_AT_CHECK)
                throw new IllegalStateException("Invalid request status");
            return Reconciliation.UNRESOLVED;
        }
    }
    /** Explicit retry sends the same persisted ID and payload; never invent a new ID. */
    void retry() throws Exception {
        synchronized (LOCK) {
            PendingDecision pending = store.load();
            requireTarget(pending);
            gateway.submit(pending);
            store.removeResolved(pending.requestId);
        }
    }
    private void requireTarget(PendingDecision pending) {
        if (pending == null || !pending.matchesTarget(host, port, database, user))
            throw new IllegalStateException("No request for this SQL target");
    }
}
