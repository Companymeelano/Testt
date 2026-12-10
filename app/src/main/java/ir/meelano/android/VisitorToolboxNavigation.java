package ir.meelano.android;

/** Keeps customer selection on the page that launched the visitor toolbox picker. */
final class VisitorToolboxNavigation {
    private VisitorToolboxNavigation() { }
    static boolean returnToToolbox(boolean standaloneVisitor, String page) {
        return standaloneVisitor && "visitor_more".equals(page);
    }
}
