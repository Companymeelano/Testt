package ir.meelano.windowsinvoice;

import java.util.Objects;

/** A stale search response must not overwrite the current query's state, even on failure. */
final class LatestSearch {
    private LatestSearch() { }
    static boolean isCurrent(long requested, long latest, String query, String current) {
        return requested == latest && Objects.equals(query, current == null ? "" : current.trim());
    }
}
