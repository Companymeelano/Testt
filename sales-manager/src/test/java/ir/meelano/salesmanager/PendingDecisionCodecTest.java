package ir.meelano.salesmanager;

import java.util.Arrays;
import java.util.UUID;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import org.junit.Test;
import static org.junit.Assert.*;

public class PendingDecisionCodecTest {
    private SecretKey key() throws Exception {
        KeyGenerator generator = KeyGenerator.getInstance("AES"); generator.init(256); return generator.generateKey();
    }
    private PendingDecision request() {
        byte[] hash = new byte[32]; hash[0] = 42;
        return new PendingDecision(UUID.randomUUID(), 123, hash, ManagerDecisionRepository.Decision.REVISION,
                "اصلاح قیمت", "sql.example.test", 1433, "sales", "manager");
    }
    @Test public void roundTripsWithoutExposingPlaintextAndDefendsHash() throws Exception {
        SecretKey key = key(); PendingDecision input = request();
        byte[] one = PendingDecisionCodec.seal(input, key), two = PendingDecisionCodec.seal(input, key);
        assertFalse(Arrays.equals(one, two));
        assertFalse(new String(one, java.nio.charset.StandardCharsets.ISO_8859_1).contains("sql.example.test"));
        PendingDecision result = PendingDecisionCodec.open(one, key);
        assertEquals(input.requestId, result.requestId); assertEquals(123, result.prefactorId);
        assertEquals(input.decision, result.decision); assertEquals("اصلاح قیمت", result.note);
        assertTrue(result.matchesTarget("sql.example.test", 1433, "sales", "manager"));
        assertFalse(result.matchesTarget("sql.example.test", 1434, "sales", "manager"));
        assertFalse(result.matchesTarget("SQL.example.test", 1433, "sales", "manager"));
        assertFalse(result.matchesTarget("sql.example.test", 1433, "other", "manager"));
        byte[] copy = result.hashCopy(); copy[0] = 0; assertEquals(42, result.hashCopy()[0]);
    }
    @Test public void tamperWrongKeyAndTruncationFailClosed() throws Exception {
        SecretKey key = key(); byte[] original = PendingDecisionCodec.seal(request(), key);
        for (int position : new int[]{0, 1, 12, 13, original.length - 1}) {
            byte[] damaged = original.clone(); damaged[position] ^= 1;
            assertThrows(Exception.class, () -> PendingDecisionCodec.open(damaged, key));
        }
        assertThrows(Exception.class, () -> PendingDecisionCodec.open(original, key()));
        assertThrows(Exception.class, () -> PendingDecisionCodec.open(Arrays.copyOf(original, original.length - 1), key));
        assertThrows(Exception.class, () -> PendingDecisionCodec.open(new byte[PendingDecisionCodec.MAX_BYTES + 1], key));
    }
    @Test public void invalidDataIsNeverSerialized() {
        assertThrows(IllegalArgumentException.class, () -> new PendingDecision(UUID.randomUUID(), 1, new byte[31],
                ManagerDecisionRepository.Decision.APPROVE, "", "host", 1433, "db", "user"));
        assertThrows(IllegalArgumentException.class, () -> new PendingDecision(UUID.randomUUID(), 1, new byte[32],
                ManagerDecisionRepository.Decision.REJECT, "\u2003", "host", 1433, "db", "user"));
        assertThrows(IllegalArgumentException.class, () -> new PendingDecision(UUID.randomUUID(), 1, new byte[32],
                ManagerDecisionRepository.Decision.APPROVE, "", "host", 0, "db", "user"));
    }
}
