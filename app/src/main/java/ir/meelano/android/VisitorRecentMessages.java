package ir.meelano.android;

import java.util.Set;

/** Difference between visible message IDs and a device-local last-opened snapshot. */
final class VisitorRecentMessages {
    private VisitorRecentMessages() { }

    static int countNew(Set<String> seen, Set<String> visibleFromOthers) {
        int count = 0;
        for (String id : visibleFromOthers) if (!seen.contains(id)) count++;
        return count;
    }
}
