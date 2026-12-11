package ir.meelano.salesmanager;

/** Strict positive decimal ID parsing; supports Persian, Arabic-Indic and ASCII digits. */
final class PrefactorIdInput {
    private PrefactorIdInput() { }
    static long parse(String input) {
        if (input == null) throw new IllegalArgumentException("Missing ID");
        String s = input.trim();
        if (s.isEmpty() || s.length() > 19) throw new IllegalArgumentException("Invalid ID");
        StringBuilder normalized = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int digit = c >= '0' && c <= '9' ? c - '0'
                    : c >= '\u06f0' && c <= '\u06f9' ? c - '\u06f0'
                    : c >= '\u0660' && c <= '\u0669' ? c - '\u0660' : -1;
            if (digit < 0) throw new IllegalArgumentException("Invalid ID");
            normalized.append((char) ('0' + digit));
        }
        try {
            long id = Long.parseLong(normalized.toString());
            if (id <= 0) throw new IllegalArgumentException("Invalid ID");
            return id;
        } catch (NumberFormatException ex) { throw new IllegalArgumentException("Invalid ID", ex); }
    }
}
