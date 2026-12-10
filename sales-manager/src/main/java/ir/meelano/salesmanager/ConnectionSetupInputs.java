package ir.meelano.salesmanager;

/** Strict parsing for an explicitly entered port; never redirect a typo to another server port. */
final class ConnectionSetupInputs {
    private ConnectionSetupInputs() { }
    static int port(String raw) {
        if (raw == null || raw.trim().isEmpty()) return 1433;
        String s = raw.trim();
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '۰' && c <= '۹') c = (char) ('0' + c - '۰');
            else if (c >= '٠' && c <= '٩') c = (char) ('0' + c - '٠');
            if (c < '0' || c > '9') return -1;
            digits.append(c);
        }
        try {
            int port = Integer.parseInt(digits.toString());
            return port >= 1 && port <= 65535 ? port : -1;
        } catch (NumberFormatException e) { return -1; }
    }
}
