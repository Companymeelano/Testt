package ir.meelano.salesmanager;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public class DecisionRecoveryCoordinatorTest {
    private static final class Store implements DecisionRecoveryCoordinator.Store {
        PendingDecision value; boolean failCreate, failRemove; final List<String> events;
        Store(List<String> events) { this.events = events; }
        @Override public void create(PendingDecision p) throws Exception {
            events.add("create"); if (failCreate || value != null) throw new IOException("cannot persist"); value = p;
        }
        @Override public PendingDecision load() { events.add("load"); return value; }
        @Override public void removeResolved(UUID id) throws Exception {
            events.add("remove"); if (failRemove) throw new IOException("cannot remove");
            if (value == null || !value.requestId.equals(id)) throw new IOException("wrong id"); value = null;
        }
    }
    private static final class Gateway implements DecisionRecoveryCoordinator.Gateway {
        boolean failSubmit, failCheck; int submissions; PendingDecision last; final List<String> events;
        ManagerDecisionRepository.RequestStatus status = ManagerDecisionRepository.RequestStatus.NOT_FOUND_AT_CHECK;
        Gateway(List<String> events) { this.events = events; }
        @Override public void submit(PendingDecision p) throws Exception {
            events.add("submit"); submissions++; last = p; if (failSubmit) throw new IOException("ambiguous");
        }
        @Override public ManagerDecisionRepository.RequestStatus check(PendingDecision p) throws Exception {
            events.add("check"); if (failCheck) throw new IOException("unknown"); return status;
        }
    }
    private PendingDecision pending() {
        return new PendingDecision(UUID.randomUUID(), 123, new byte[32], ManagerDecisionRepository.Decision.REVISION,
                "اصلاح", "sql.example", 1433, "sales", "manager");
    }
    private DecisionRecoveryCoordinator coordinator(Store store, Gateway gateway) {
        return new DecisionRecoveryCoordinator(store, gateway, "sql.example", 1433, "sales", "manager");
    }
    @Test public void persistsBeforeNetworkAndClearsOnlyAfterSuccess() throws Exception {
        List<String> events = new ArrayList<>(); Store store = new Store(events); Gateway gateway = new Gateway(events);
        coordinator(store, gateway).begin(pending());
        assertEquals(java.util.Arrays.asList("create", "submit", "remove"), events); assertNull(store.value);
    }
    @Test public void failedPersistenceNeverSendsAndFailureToSubmitPreservesExactRequest() throws Exception {
        List<String> events = new ArrayList<>(); Store store = new Store(events); Gateway gateway = new Gateway(events);
        store.failCreate = true; PendingDecision request = pending();
        assertThrows(IOException.class, () -> coordinator(store, gateway).begin(request)); assertEquals(0, gateway.submissions);
        store.failCreate = false; gateway.failSubmit = true;
        assertThrows(IOException.class, () -> coordinator(store, gateway).begin(request)); assertSame(request, store.value);
        gateway.failSubmit = false; coordinator(store, gateway).retry();
        assertSame(request, gateway.last); assertNull(store.value);
    }
    @Test public void notFoundIsNotFailureAndChangedTargetCannotSendOrClear() throws Exception {
        List<String> events = new ArrayList<>(); Store store = new Store(events); Gateway gateway = new Gateway(events);
        PendingDecision request = pending(); store.value = request;
        assertEquals(DecisionRecoveryCoordinator.Reconciliation.UNRESOLVED, coordinator(store, gateway).reconcile());
        assertSame(request, store.value); assertEquals(0, gateway.submissions);
        DecisionRecoveryCoordinator wrong = new DecisionRecoveryCoordinator(store, gateway, "other", 1433, "sales", "manager");
        assertThrows(IllegalStateException.class, wrong::reconcile); assertThrows(IllegalStateException.class, wrong::retry);
        assertSame(request, store.value); assertEquals(0, gateway.submissions);
        gateway.status = ManagerDecisionRepository.RequestStatus.APPLIED;
        assertEquals(DecisionRecoveryCoordinator.Reconciliation.APPLIED_AND_REMOVED, coordinator(store, gateway).reconcile());
        assertNull(store.value);
    }
    @Test public void unknownCheckAndFailedRemovalNeverPretendToResolve() throws Exception {
        List<String> events = new ArrayList<>(); Store store = new Store(events); Gateway gateway = new Gateway(events);
        store.value = pending(); gateway.failCheck = true;
        assertThrows(IOException.class, () -> coordinator(store, gateway).reconcile()); assertNotNull(store.value);
        gateway.failCheck = false; gateway.status = ManagerDecisionRepository.RequestStatus.APPLIED; store.failRemove = true;
        assertThrows(IOException.class, () -> coordinator(store, gateway).reconcile()); assertNotNull(store.value);
        assertThrows(IOException.class, () -> coordinator(store, gateway).retry()); assertNotNull(store.value);
    }
}
