package ir.meelano.android;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/** Stable, non-secret namespace for account- and database-scoped local caches/drafts. */
final class MeelanoLocalOwnership {
    private MeelanoLocalOwnership() { }

    static String namespace(String packageName, String databaseIdentity, String username,
                            Integer userId, Integer visitorId, String role, String permissions) {
        StringBuilder material = new StringBuilder(256);
        append(material, packageName);
        append(material, databaseIdentity);
        append(material, normalize(username));
        append(material, userId == null ? "" : String.valueOf(userId));
        append(material, visitorId == null ? "" : String.valueOf(visitorId));
        append(material, normalize(role));
        append(material, normalize(permissions));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(material.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest) hex.append(String.format(Locale.ROOT, "%02x", value & 0xff));
            return hex.toString();
        } catch (Exception unavailable) {
            // Fail closed rather than collapsing all accounts onto one local-storage namespace.
            throw new IllegalStateException("SHA-256 is unavailable", unavailable);
        }
    }

    static boolean matchesOwner(String expectedOwner, String currentOwner) {
        return expectedOwner != null && !expectedOwner.trim().isEmpty() && expectedOwner.equals(currentOwner);
    }

    private static void append(StringBuilder target, String value) {
        String safe = value == null ? "" : value;
        target.append(safe.length()).append(':').append(safe).append('|');
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
