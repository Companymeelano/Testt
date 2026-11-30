package ir.meelano.windowsinvoice;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Local reminders, independent of accounting transactions and SQL. */
final class PaymentReminders {
    enum Priority {
        HIGH("بالا"), NORMAL("معمولی"), LOW("پایین");
        final String label;
        Priority(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }
    record Entry(String id, String title, String party, String due, Priority priority,
                 BigDecimal amount, BigDecimal paid, boolean done, String note) {
        Entry {
            if (id == null || !id.matches("[0-9a-f-]{36}")) throw new IllegalArgumentException("شناسه نامعتبر است.");
            title = clean(title, 160, true);
            party = clean(party, 160, false);
            note = clean(note, 1000, false);
            if (!PersianDate.isValidJalaliDate(due)) throw new IllegalArgumentException("تاریخ سررسید شمسی معتبر نیست؛ نمونه: ۱۴۰۵/۰۹/۰۱");
            if (priority == null || amount == null || paid == null || amount.signum() < 0 || paid.signum() < 0
                    || paid.compareTo(amount) > 0 || amount.scale() > 2 || paid.scale() > 2
                    || amount.precision() > 18 || paid.precision() > 18)
                throw new IllegalArgumentException("مبلغ‌ها باید نامنفی باشند و پرداخت‌شده از کل بیشتر نباشد.");
        }
        BigDecimal remaining() { return amount.subtract(paid); }
        Entry withDone(boolean value) { return new Entry(id, title, party, due, priority, amount, paid, value, note); }
        boolean overdue(String today) { return !done && due.compareTo(today) < 0; }
    }

    private static String clean(String value, int max, boolean required) {
        String result = value == null ? "" : value.trim();
        if ((required && result.isEmpty()) || result.length() > max || result.indexOf('\u0000') >= 0)
            throw new IllegalArgumentException("عنوان الزامی است و طول متن باید مجاز باشد.");
        return result;
    }
    static String newId() { return UUID.randomUUID().toString(); }
    static String normalizeDigits(String text) {
        StringBuilder out = new StringBuilder();
        for (char c : text.trim().toCharArray()) {
            if (c >= '۰' && c <= '۹') c = (char) ('0' + c - '۰');
            else if (c >= '٠' && c <= '٩') c = (char) ('0' + c - '٠');
            out.append(c);
        }
        return out.toString();
    }
    static BigDecimal parseAmount(String text) {
        try {
            String s = normalizeDigits(text).replace(",", "").replace("٬", "");
            if (s.isBlank()) return BigDecimal.ZERO;
            if (!s.matches("[0-9]{1,18}(\\.[0-9]{1,2})?")) throw new IllegalArgumentException();
            return new BigDecimal(s);
        } catch (RuntimeException ex) { throw new IllegalArgumentException("مبلغ را به صورت عدد غیرمنفی با حداکثر دو رقم اعشار وارد کنید."); }
    }
    static List<Entry> sorted(List<Entry> entries) {
        return entries.stream().sorted(Comparator.comparing(Entry::done)
                .thenComparing(Entry::priority).thenComparing(Entry::due)
                .thenComparing(Entry::title).thenComparing(Entry::id)).toList();
    }
    static Path defaultPath() {
        String local = System.getenv("LOCALAPPDATA");
        return local != null && !local.isBlank() ? Path.of(local, "MEELANO", "WindowsInvoice", "payment-reminders-v1.txt")
                : Path.of(System.getProperty("user.home", "."), ".config", "MEELANO", "WindowsInvoice", "payment-reminders-v1.txt");
    }

    static final class Store {
        private final Path path;
        Store(Path path) { this.path = path.toAbsolutePath(); }
        List<Entry> load() throws IOException { return locked(null, false); }
        void save(Entry entry) throws IOException { locked(entry, false); }
        void delete(String id) throws IOException {
            locked(new Entry(id, "delete", "", "1400/01/01", Priority.NORMAL, BigDecimal.ZERO, BigDecimal.ZERO, false, ""), true);
        }
        private List<Entry> locked(Entry change, boolean delete) throws IOException {
            Files.createDirectories(path.getParent());
            Path lockPath = path.resolveSibling(path.getFileName() + ".lock");
            try (FileChannel channel = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock ignored = channel.lock()) {
                List<Entry> list = read();
                if (change != null) {
                    list.removeIf(item -> item.id().equals(change.id()));
                    if (!delete) list.add(change);
                    write(list);
                }
                return sorted(list);
            }
        }
        private List<Entry> read() throws IOException {
            List<Entry> list = new ArrayList<>();
            if (!Files.exists(path)) return list;
            try {
                List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
                if (lines.isEmpty() || !lines.get(0).equals("MEELANO-PAYMENT-REMINDERS-1")) throw new IOException("فرمت دفتر یادآوری معتبر نیست.");
                for (int i = 1; i < lines.size(); i++) {
                    String[] f = lines.get(i).split("\\|", -1);
                    if (f.length != 9 || (!f[7].equals("0") && !f[7].equals("1"))) throw new IllegalArgumentException();
                    Entry e = new Entry(f[0], decode(f[1]), decode(f[2]), f[3], Priority.valueOf(f[4]),
                            new BigDecimal(f[5]), new BigDecimal(f[6]), f[7].equals("1"), decode(f[8]));
                    if (list.stream().anyMatch(old -> old.id().equals(e.id()))) throw new IllegalArgumentException();
                    list.add(e);
                }
                return list;
            } catch (RuntimeException e) { throw new IOException("دفتر یادآوری آسیب دیده است؛ برای جلوگیری از حذف داده، تغییری ذخیره نشد.", e); }
        }
        private void write(List<Entry> list) throws IOException {
            List<String> lines = new ArrayList<>();
            lines.add("MEELANO-PAYMENT-REMINDERS-1");
            for (Entry e : list) lines.add(String.join("|", e.id(), encode(e.title()), encode(e.party()), e.due(),
                    e.priority().name(), e.amount().toPlainString(), e.paid().toPlainString(), e.done() ? "1" : "0", encode(e.note())));
            Path temp = Files.createTempFile(path.getParent(), "reminders-", ".tmp");
            try {
                Files.write(temp, lines, StandardCharsets.UTF_8);
                try { Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
                catch (AtomicMoveNotSupportedException e) { Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING); }
            } finally { Files.deleteIfExists(temp); }
        }
        private static String encode(String s) { return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8)); }
        private static String decode(String s) {
            try {
                // Never silently replace invalid bytes and later overwrite a damaged reminder file.
                return StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(Base64.getDecoder().decode(s))).toString();
            } catch (CharacterCodingException e) {
                throw new IllegalArgumentException("Invalid UTF-8 in reminder file", e);
            }
        }
    }
}
