package ir.meelano.salesmanager;

/** Client-side guard only; server authorization and isolated-test policy remain mandatory. */
final class DecisionUiPolicy {
    private DecisionUiPolicy() { }
    static boolean canStart(boolean debug, boolean[] visitedPages) {
        if (!debug || visitedPages == null || visitedPages.length == 0) return false;
        for (boolean visited : visitedPages) if (!visited) return false;
        return true;
    }
}
