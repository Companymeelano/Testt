package ir.meelano.salesmanager;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

/** Two methods invoked as separate instrumentation processes with a force-stop between them. */
public class PendingDecisionRestartTest {
    private static final UUID REQUEST = UUID.nameUUIDFromBytes("synthetic-restart-test".getBytes(StandardCharsets.UTF_8));
    private Context context() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }
    @Test public void writeBeforeStop() throws Exception {
        Context app = context(); File base = new File(app.getFilesDir(), "pending_decision_v1.bin");
        for (String suffix : new String[]{"", ".bak", ".new"}) {
            File file = new File(base.getPath() + suffix);
            if (file.exists() && !file.delete()) throw new AssertionError("Could not reset isolated test journal");
        }
        byte[] hash = new byte[32]; hash[0] = 42;
        PendingDecision request = new PendingDecision(REQUEST, 123, hash, ManagerDecisionRepository.Decision.REJECT,
                "آزمایش بازیابی", "synthetic.invalid", 1433, "dummy_database", "dummy_user");
        new PendingDecisionStore(app).create(request);
    }
    @Test public void readAfterStop() throws Exception {
        PendingDecisionStore store = new PendingDecisionStore(context());
        PendingDecision restored = store.load();
        assertNotNull(restored); assertEquals(REQUEST, restored.requestId); assertEquals(123, restored.prefactorId);
        assertEquals(42, restored.hashCopy()[0]); assertEquals(ManagerDecisionRepository.Decision.REJECT, restored.decision);
        assertEquals("آزمایش بازیابی", restored.note);
        assertTrue(restored.matchesTarget("synthetic.invalid", 1433, "dummy_database", "dummy_user"));
        store.removeResolved(REQUEST); assertNull(store.load());
    }
}
