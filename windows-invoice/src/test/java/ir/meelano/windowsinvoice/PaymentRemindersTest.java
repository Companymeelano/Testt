package ir.meelano.windowsinvoice;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class PaymentRemindersTest {
    @TempDir Path dir;
    private PaymentReminders.Entry item(String title, String date, PaymentReminders.Priority priority) {
        return new PaymentReminders.Entry(PaymentReminders.newId(), title, "طرف | حساب", date, priority,
                new BigDecimal("1000"), new BigDecimal("200"), false, "خط یک\nخط دو");
    }
    @Test void amountsDatesAndPriorityAreValidated() {
        assertEquals(new BigDecimal("1234.50"), PaymentReminders.parseAmount("۱٬۲۳۴.۵۰"));
        assertThrows(IllegalArgumentException.class, () -> PaymentReminders.parseAmount("-1"));
        assertThrows(IllegalArgumentException.class, () -> PaymentReminders.parseAmount("1.234"));
        assertThrows(IllegalArgumentException.class, () -> item("x", "1404/12/30", PaymentReminders.Priority.NORMAL));
        assertThrows(IllegalArgumentException.class, () -> new PaymentReminders.Entry(PaymentReminders.newId(), "x", "", "1405/01/01", PaymentReminders.Priority.NORMAL, BigDecimal.ONE, BigDecimal.TEN, false, ""));
    }
    @Test void prioritySortsBeforeDateAndCompletedAreLast() {
        var low = item("low", "1405/01/01", PaymentReminders.Priority.LOW);
        var high = item("high", "1405/02/01", PaymentReminders.Priority.HIGH);
        var done = item("done", "1404/01/01", PaymentReminders.Priority.HIGH).withDone(true);
        assertEquals(List.of(high, low, done), PaymentReminders.sorted(List.of(done, low, high)));
        assertTrue(low.overdue("1405/01/02"));
        assertFalse(done.overdue("1405/01/02"));
        assertEquals(new BigDecimal("800"), low.remaining());
    }
    @Test void persistentEditsCompletionDeletionAndCorruption() throws Exception {
        Path file = dir.resolve("reminders.txt");
        var store = new PaymentReminders.Store(file);
        var a = item("اجاره", "1405/01/01", PaymentReminders.Priority.HIGH);
        var b = item("چک", "1405/02/01", PaymentReminders.Priority.NORMAL);
        store.save(a); store.save(b); store.save(a.withDone(true));
        assertEquals(2, store.load().size());
        assertEquals(a.withDone(true), store.load().get(1));
        store.delete(b.id());
        assertEquals(List.of(a.withDone(true)), store.load());
        Files.writeString(file, "MEELANO-PAYMENT-REMINDERS-1\ninvalid\n");
        assertThrows(IOException.class, () -> store.save(b));
        assertTrue(Files.readString(file).contains("invalid"));
    }
    @Test void malformedEncodedTextIsNeverSilentlyOverwritten() throws Exception {
        Path file = dir.resolve("invalid-utf8.txt");
        var store = new PaymentReminders.Store(file);
        var entry = item("نمونه", "1405/01/01", PaymentReminders.Priority.NORMAL);
        // /w== is valid Base64 but not a valid UTF-8 string.
        String corrupt = "MEELANO-PAYMENT-REMINDERS-1\n" + entry.id()
                + "|/w==||1405/01/01|NORMAL|1000|0|0|\n";
        Files.writeString(file, corrupt);
        assertThrows(IOException.class, store::load);
        assertThrows(IOException.class, () -> store.save(entry));
        assertThrows(IOException.class, () -> store.delete(entry.id()));
        assertEquals(corrupt, Files.readString(file));
    }
    @Test void menuIsLimitedToFinanceRoles() {
        assertTrue(WindowsRoleMenus.allows("admin", WindowsRoleMenus.PAYMENT_REMINDERS));
        assertTrue(WindowsRoleMenus.allows("accountant", WindowsRoleMenus.PAYMENT_REMINDERS));
        assertFalse(WindowsRoleMenus.allows("seller", WindowsRoleMenus.PAYMENT_REMINDERS));
        assertFalse(WindowsRoleMenus.allows("warehouse", WindowsRoleMenus.PAYMENT_REMINDERS));
    }
}
