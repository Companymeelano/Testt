package ir.meelano.salesmanager;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyStore;
import java.util.UUID;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/** Runs only against the isolated debug application's private files. */
public class PendingDecisionStoreDeviceTest {
    private Context app;
    private File file;
    private PendingDecisionStore store;
    @Before public void setUp() {
        app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        file = new File(app.getFilesDir(), "pending_decision_v1.bin"); clean();
        store = new PendingDecisionStore(app);
    }
    @After public void tearDown() { clean(); }
    private void clean() {
        if (file == null) return;
        for (String suffix : new String[]{"", ".bak", ".new"}) {
            File candidate = new File(file.getPath() + suffix);
            if (candidate.exists() && !candidate.delete()) throw new AssertionError("Test cleanup failed");
        }
    }
    private PendingDecision pending() {
        byte[] hash = new byte[32]; hash[0] = 7;
        return new PendingDecision(UUID.randomUUID(), 12, hash, ManagerDecisionRepository.Decision.REVISION,
                "دلیل آزمایشی", "synthetic.invalid", 1433, "dummy_database", "dummy_user");
    }
    @Test public void encryptedJournalSurvivesNewStoreAndRejectsOverwrite() throws Exception {
        assertNull(store.load()); PendingDecision value = pending(); store.create(value);
        byte[] raw = Files.readAllBytes(file.toPath());
        assertFalse(new String(raw, StandardCharsets.ISO_8859_1).contains("dummy_database"));
        PendingDecision restored = new PendingDecisionStore(app).load();
        assertEquals(value.requestId, restored.requestId); assertEquals(value.note, restored.note);
        assertTrue(restored.matchesTarget("synthetic.invalid", 1433, "dummy_database", "dummy_user"));
        assertThrows(IllegalStateException.class, () -> store.create(pending()));
        assertThrows(IllegalStateException.class, () -> store.removeResolved(UUID.randomUUID()));
        assertEquals(value.requestId, store.load().requestId);
        store.removeResolved(value.requestId); assertNull(store.load());
    }
    @Test public void damagedCiphertextDoesNotBecomeAnEmptyOrOverwritableJournal() throws Exception {
        store.create(pending()); byte[] raw = Files.readAllBytes(file.toPath()); raw[raw.length - 1] ^= 1;
        try (FileOutputStream out = new FileOutputStream(file)) { out.write(raw); out.getFD().sync(); }
        assertThrows(Exception.class, () -> store.load());
        assertThrows(IllegalStateException.class, () -> store.create(pending()));
        assertTrue(file.exists());
    }
    @Test public void missingKeystoreKeyDoesNotEraseExistingRequest() throws Exception {
        store.create(pending());
        KeyStore keys = KeyStore.getInstance("AndroidKeyStore"); keys.load(null);
        keys.deleteEntry("sales_pending_decision_v1");
        assertThrows(Exception.class, () -> store.load());
        assertThrows(IllegalStateException.class, () -> store.create(pending()));
        assertTrue(file.exists());
    }
}
