package ir.meelano.salesmanager;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Properties;
import java.util.UUID;

/** Synthetic-only test against a temporary local SQL Server; never use real credentials. */
public final class DecisionJdbcSmoke {
    private static final class MemoryStore implements DecisionRecoveryCoordinator.Store {
        byte[] encrypted; final javax.crypto.SecretKey key;
        MemoryStore(javax.crypto.SecretKey key) { this.key = key; }
        @Override public void create(PendingDecision request) throws Exception {
            if (encrypted != null) throw new IllegalStateException("Existing request");
            encrypted = PendingDecisionCodec.seal(request, key);
        }
        @Override public PendingDecision load() throws Exception {
            return encrypted == null ? null : PendingDecisionCodec.open(encrypted, key);
        }
        @Override public void removeResolved(UUID id) throws Exception {
            PendingDecision found = load();
            if (found == null || !found.requestId.equals(id)) throw new IllegalStateException("Wrong request");
            encrypted = null;
        }
    }
    public static void main(String[] args) throws Exception {
        Class.forName("net.sourceforge.jtds.jdbc.Driver");
        final String password = System.getenv("SYNTHETIC_SQL_PASSWORD");
        if (password == null || password.isEmpty()) throw new IllegalStateException("Missing synthetic credential");
        ManagerDecisionRepository repo = new ManagerDecisionRepository(() -> {
            Properties p = new Properties(); p.setProperty("user", "synth_manager"); p.setProperty("password", password);
            p.setProperty("charset", "UTF-8"); p.setProperty("sendStringParametersAsUnicode", "true");
            return DriverManager.getConnection("jdbc:jtds:sqlserver://127.0.0.1:1433/arena_sales_synthetic;loginTimeout=5;socketTimeout=30;", p);
        });
        new ManagerAccessCheck(() -> {
            Properties p = new Properties(); p.setProperty("user", "synth_manager"); p.setProperty("password", password);
            return DriverManager.getConnection("jdbc:jtds:sqlserver://127.0.0.1:1433/arena_sales_synthetic;loginTimeout=5;socketTimeout=30;", p);
        }).verify();
        ManagerPrefactorsRepository pages = new ManagerPrefactorsRepository(() -> {
            Properties p = new Properties(); p.setProperty("user", "synth_manager"); p.setProperty("password", password);
            return DriverManager.getConnection("jdbc:jtds:sqlserver://127.0.0.1:1433/arena_sales_synthetic;loginTimeout=5;socketTimeout=30;", p);
        });
        java.util.List<ManagerPrefactorsRepository.Prefactor> latest = pages.list();
        if (latest.size() != 5 || latest.get(0).id != 902 || pages.items(902).size() != 1)
            throw new AssertionError("Invalid direct synthetic prefactors or items");
        java.util.List<ManagerPrefactorsRepository.Prefactor> older = pages.listBefore(3);
        if (older.size() != 2 || older.get(0).id != 2 || older.get(1).id != 1)
            throw new AssertionError("Invalid synthetic prefactor page");
        if (pages.findById(902) == null || pages.findById(902).id != 902 || pages.findById(900000) != null)
            throw new AssertionError("Invalid synthetic exact prefactor lookup");
        ManagerVisitLocationRepository locations = new ManagerVisitLocationRepository(() -> {
            Properties p = new Properties(); p.setProperty("user", "synth_manager"); p.setProperty("password", password);
            return DriverManager.getConnection("jdbc:jtds:sqlserver://127.0.0.1:1433/arena_sales_synthetic;loginTimeout=5;socketTimeout=30;", p);
        });
        ManagerVisitLocationRepository.Coordinates point = locations.get(61);
        if (point == null || Math.abs(point.latitude - 35.7) > 0.0001 || Math.abs(point.longitude - 51.4) > 0.0001
                || locations.get(999999) != null) throw new AssertionError("Invalid synthetic visit location");
        ManagerCustomerRequestsRepository requests = new ManagerCustomerRequestsRepository(() -> {
            Properties p = new Properties(); p.setProperty("user", "synth_manager"); p.setProperty("password", password);
            return DriverManager.getConnection("jdbc:jtds:sqlserver://127.0.0.1:1433/arena_sales_synthetic;loginTimeout=5;socketTimeout=30;", p);
        });
        java.util.List<ManagerCustomerRequestsRepository.Request> customerRequests = requests.list();
        if (customerRequests.size() != 1 || customerRequests.get(0).id != 71 || !"pending".equals(customerRequests.get(0).status))
            throw new AssertionError("Invalid synthetic customer requests");
        ManagerDecisionRepository.Review review = repo.review(902);
        if (!review.headerXml.contains("customer") || !review.itemsXml.contains("item") || review.hashCopy().length != 32)
            throw new AssertionError("Review did not include synthetic header and items");
        DecisionSnapshotParser.Snapshot snapshot = DecisionSnapshotParser.parse(review);
        if (snapshot.header.isEmpty() || snapshot.items.size() != 1 || snapshot.items.get(0).isEmpty())
            throw new AssertionError("Structured review is incomplete");
        if (snapshot.header.stream().noneMatch(f -> f.name.equals("customer_name") && f.value.equals("customer")))
            throw new AssertionError("Header fields were not preserved");
        if (snapshot.items.get(0).stream().noneMatch(f -> f.name.equals("product_name") && f.value.equals("item")))
            throw new AssertionError("Item fields were not preserved");
        UUID request = UUID.randomUUID();
        if (repo.checkRequest(request, review, ManagerDecisionRepository.Decision.REVISION, "اصلاح نمونه")
                != ManagerDecisionRepository.RequestStatus.NOT_FOUND_AT_CHECK)
            throw new AssertionError("Unknown request marked applied");
        javax.crypto.KeyGenerator keys = javax.crypto.KeyGenerator.getInstance("AES"); keys.init(256);
        javax.crypto.SecretKey key = keys.generateKey();
        PendingDecision pending = PendingDecision.fromReview(request, review, ManagerDecisionRepository.Decision.REVISION,
                "اصلاح نمونه", "127.0.0.1", 1433, "arena_sales_synthetic", "synth_manager");
        MemoryStore journal = new MemoryStore(key);
        DecisionRecoveryCoordinator.Gateway uncertain = new DecisionRecoveryCoordinator.Gateway() {
            @Override public void submit(PendingDecision p) throws Exception {
                if (repo.submitPending(p, "127.0.0.1", 1433, "arena_sales_synthetic", "synth_manager"))
                    throw new AssertionError("First decision marked repeated");
                throw new java.io.IOException("Simulated lost response after commit");
            }
            @Override public ManagerDecisionRepository.RequestStatus check(PendingDecision p) throws Exception {
                return repo.checkPending(p, "127.0.0.1", 1433, "arena_sales_synthetic", "synth_manager");
            }
        };
        DecisionRecoveryCoordinator coordinator = new DecisionRecoveryCoordinator(journal, uncertain,
                "127.0.0.1", 1433, "arena_sales_synthetic", "synth_manager");
        try { coordinator.begin(pending); throw new AssertionError("Lost response was not simulated"); }
        catch (java.io.IOException expected) { /* committed response is ambiguous */ }
        if (journal.load() == null) throw new AssertionError("Ambiguous request lost from journal");
        if (coordinator.reconcile() != DecisionRecoveryCoordinator.Reconciliation.APPLIED_AND_REMOVED || journal.load() != null)
            throw new AssertionError("Committed request was not reconciled");
        if (repo.checkRequest(request, review, ManagerDecisionRepository.Decision.REVISION, "اصلاح نمونه")
                != ManagerDecisionRepository.RequestStatus.APPLIED)
            throw new AssertionError("Committed request not recovered");
        try {
            repo.checkRequest(request, review, ManagerDecisionRepository.Decision.REVISION, "تغییر متفاوت");
            throw new AssertionError("Mismatched payload accepted");
        } catch (java.sql.SQLException expected) { /* collision is rejected */ }
        PendingDecision restored = PendingDecisionCodec.open(PendingDecisionCodec.seal(pending, key), key);
        if (repo.checkPending(restored, "127.0.0.1", 1433, "arena_sales_synthetic", "synth_manager")
                != ManagerDecisionRepository.RequestStatus.APPLIED)
            throw new AssertionError("Restored request could not recover its status");
        if (!repo.submitPending(restored, "127.0.0.1", 1433, "arena_sales_synthetic", "synth_manager"))
            throw new AssertionError("Restored decision retry was not recognized");
        try {
            repo.submitPending(restored, "other-host", 1433, "arena_sales_synthetic", "synth_manager");
            throw new AssertionError("Changed target accepted");
        } catch (IllegalArgumentException expected) { /* fail before connecting */ }

        System.out.println("Synthetic jTDS decision review and idempotent retry passed.");
    }
}
