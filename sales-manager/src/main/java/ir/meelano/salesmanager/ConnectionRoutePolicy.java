package ir.meelano.salesmanager;

/** Never silently use an old address when credentials or the network change. */
final class ConnectionRoutePolicy {
    private ConnectionRoutePolicy() { }
    static String select(String last, boolean hasLan, boolean hasWan) {
        if ("lan".equals(last)) return hasLan ? "lan" : "";
        if ("wan".equals(last)) return hasWan ? "wan" : "";
        if (hasLan == hasWan) return "";
        return hasLan ? "lan" : "wan";
    }
}
