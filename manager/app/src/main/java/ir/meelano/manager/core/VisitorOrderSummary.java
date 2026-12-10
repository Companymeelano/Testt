package ir.meelano.manager.core;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/** Summary of the records actually loaded, not an unbounded server-wide total. */
public final class VisitorOrderSummary {
    public static final class Group {
        public int count;
        public int missingAmounts;
        public BigDecimal total = BigDecimal.ZERO;
    }
    private final Map<String, Group> groups = new LinkedHashMap<>();
    public final Group all = new Group();

    public void add(String visitorId, String username, BigDecimal amount) {
        String id = visitorId == null ? "" : visitorId.trim();
        String user = username == null ? "" : username.trim();
        String key = id.isEmpty() && user.isEmpty() ? "ویزیتور نامشخص" : user.isEmpty() ? "کد " + id : id.isEmpty() ? user : user + " • کد " + id;
        Group group = groups.get(key);
        if (group == null) { group = new Group(); groups.put(key, group); }
        addTo(group, amount);
        addTo(all, amount);
    }
    private static void addTo(Group g, BigDecimal amount) {
        g.count++;
        if (amount == null) g.missingAmounts++;
        else g.total = g.total.add(amount);
    }
    public Map<String, Group> groups() { return java.util.Collections.unmodifiableMap(groups); }
}
