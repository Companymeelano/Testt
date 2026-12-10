package ir.meelano.salesmanager;

/** An offline UI preview never grants data access or financial actions. */
final class PreviewPolicy {
    private PreviewPolicy() { }
    static boolean canReadRealData() { return false; }
    static boolean canApprove() { return false; }
}
