package ir.meelano.android;

/** Validation and formatting for the user's optional SQL Server address and TCP port. */
final class MeelanoServerEndpoint {
    static final int DEFAULT_PORT = 1433;

    private MeelanoServerEndpoint() { }

    static String cleanHost(String raw) {
        return raw == null ? "" : normalizeDigits(raw.trim());
    }

    /** Empty override means keep the app's configured default host. */
    static boolean validHostOverride(String raw) {
        String value = cleanHost(raw);
        return value.isEmpty() || validHost(value);
    }

    static boolean validHost(String raw) {
        String value = cleanHost(raw);
        if (value.isEmpty()) return false;
        boolean bracketed = value.startsWith("[") || value.endsWith("]");
        if (bracketed) {
            if (!(value.startsWith("[") && value.endsWith("]") && value.length() > 2)) return false;
            value = value.substring(1, value.length() - 1);
        }
        if (value.isEmpty() || value.length() > 253) return false;
        // Hostnames may be DNS names, IPv4 literals, or IPv6 literals (optionally with a zone).
        // Excluding URI/JDBC delimiters prevents host input from injecting jTDS URL options.
        if (value.indexOf(':') >= 0) {
            String address = value;
            int zone = address.indexOf('%');
            if (zone >= 0) {
                String zoneId = address.substring(zone + 1);
                if (zoneId.isEmpty() || !zoneId.matches("[A-Za-z0-9_.-]+")) return false;
                address = address.substring(0, zone);
            }
            return validIpv6(address);
        }
        if (bracketed) return false;
        if (value.matches("[0-9.]+")) return validIpv4(value);
        return value.matches("[A-Za-z0-9._-]+");
    }

    private static boolean validIpv6(String address) {
        if (address == null || address.isEmpty() || address.contains(":::")
                || !address.matches("[0-9A-Fa-f:.]+")) return false;
        int compression = address.indexOf("::");
        if (compression >= 0 && address.indexOf("::", compression + 2) >= 0) return false;
        if (compression < 0) return ipv6Groups(address, true) == 8;

        String left = address.substring(0, compression);
        String right = address.substring(compression + 2);
        int leftGroups = ipv6Groups(left, false);
        int rightGroups = ipv6Groups(right, true);
        if (leftGroups < 0 || rightGroups < 0) return false;
        int groups = leftGroups + rightGroups;
        // A double colon must stand for at least one omitted 16-bit group.
        return groups < 8;
    }

    /** Returns -1 for malformed components; an embedded IPv4 tail counts as two groups. */
    private static int ipv6Groups(String side, boolean mayContainIpv4Tail) {
        if (side == null || side.isEmpty()) return 0;
        String[] parts = side.split(":", -1);
        int count = 0;
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty()) return -1;
            if (part.indexOf('.') >= 0) {
                if (!mayContainIpv4Tail || i != parts.length - 1 || !validIpv4(part)) return -1;
                count += 2;
            } else {
                if (!part.matches("[0-9A-Fa-f]{1,4}")) return -1;
                count++;
            }
        }
        return count;
    }

    private static boolean validIpv4(String address) {
        String[] octets = address.split("\\.", -1);
        if (octets.length != 4) return false;
        for (String octet : octets) {
            if (!octet.matches("[0-9]{1,3}")) return false;
            try { if (Integer.parseInt(octet) > 255) return false; }
            catch (NumberFormatException ignored) { return false; }
        }
        return true;
    }

    /** Empty override means SQL Server's standard port, 1433. */
    static boolean validPortOverride(String raw) {
        String value = normalizeDigits(raw == null ? "" : raw.trim());
        if (value.isEmpty()) return true;
        if (!value.matches("[0-9]+")) return false;
        try {
            int port = Integer.parseInt(value);
            return port >= 1 && port <= 65535;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    static int parsePort(String raw) {
        String value = normalizeDigits(raw == null ? "" : raw.trim());
        if (value.isEmpty()) return DEFAULT_PORT;
        try {
            int port = Integer.parseInt(value);
            return port >= 1 && port <= 65535 ? port : DEFAULT_PORT;
        } catch (NumberFormatException ignored) {
            return DEFAULT_PORT;
        }
    }

    /** Socket APIs take an unbracketed IPv6 host. */
    static String socketHost(String raw) {
        String host = cleanHost(raw);
        return host.startsWith("[") && host.endsWith("]")
                ? host.substring(1, host.length() - 1) : host;
    }

    /** jTDS expects IPv6 hosts in brackets when the port is specified separately. */
    static String jdbcHost(String raw) {
        String host = socketHost(raw);
        return host.indexOf(':') >= 0 ? "[" + host + "]" : host;
    }

    static String normalizeDigits(String raw) {
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= '\u06f0' && c <= '\u06f9') c = (char) ('0' + c - '\u06f0');
            else if (c >= '\u0660' && c <= '\u0669') c = (char) ('0' + c - '\u0660');
            out.append(c);
        }
        return out.toString();
    }
}
