package ir.meelano.salesmanager;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Properties;
import java.util.UUID;

/** Synthetic-only test against a temporary local SQL Server; never use real credentials. */
public final class DecisionJdbcSmoke {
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
        java.util.List<ManagerPrefactorsRepository.Prefactor> older = pages.listBefore(3);
        if (older.size() != 2 || older.get(0).id != 2 || older.get(1).id != 1)
            throw new AssertionError("Invalid synthetic prefactor page");
        if (pages.findById(902) == null || pages.findById(902).id != 902 || pages.findById(900000) != null)
            throw new AssertionError("Invalid synthetic exact prefactor lookup");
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
        if (repo.submit(request, review, ManagerDecisionRepository.Decision.REVISION, "اصلاح نمونه"))
            throw new AssertionError("First decision was incorrectly marked repeated");
        if (repo.checkRequest(request, review, ManagerDecisionRepository.Decision.REVISION, "اصلاح نمونه")
                != ManagerDecisionRepository.RequestStatus.APPLIED)
            throw new AssertionError("Committed request not recovered");
        try {
            repo.checkRequest(request, review, ManagerDecisionRepository.Decision.REVISION, "تغییر متفاوت");
            throw new AssertionError("Mismatched payload accepted");
        } catch (java.sql.SQLException expected) { /* collision is rejected */ }
        javax.crypto.KeyGenerator keys = javax.crypto.KeyGenerator.getInstance("AES"); keys.init(256);
        javax.crypto.SecretKey key = keys.generateKey();
        PendingDecision pending = PendingDecision.fromReview(request, review, ManagerDecisionRepository.Decision.REVISION,
                "اصلاح نمونه", "127.0.0.1", 1433, "arena_sales_synthetic", "synth_manager");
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
