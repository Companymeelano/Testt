package ir.meelano.salesmanager;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.security.KeyStore;
import java.util.UUID;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/** Experimental single-entry journal. Not wired to UI, retry, or production. */
final class PendingDecisionStore implements DecisionRecoveryCoordinator.Store {
    private static final Object LOCK = new Object();
    private static final String KEY = "sales_pending_decision_v1";
    private final AtomicFile file;
    PendingDecisionStore(Context context) {
        file = new AtomicFile(new File(context.getApplicationContext().getFilesDir(), "pending_decision_v1.bin"));
    }
    /** Persist before attempting a write; never silently overwrite an unresolved request. */
    @Override public void create(PendingDecision pending) throws Exception {
        synchronized (LOCK) {
            if (readBytes() != null) throw new IllegalStateException("Unresolved decision exists");
            byte[] encoded = PendingDecisionCodec.seal(pending, key(true));
            FileOutputStream out = null;
            try {
                out = file.startWrite(); out.write(encoded); file.finishWrite(out); out = null;
            } finally { if (out != null) file.failWrite(out); }
        }
    }
    /** Null only when no journal exists. Corruption or key loss is an error, never absence. */
    @Override public PendingDecision load() throws Exception {
        synchronized (LOCK) {
            byte[] encoded = readBytes();
            return encoded == null ? null : PendingDecisionCodec.open(encoded, key(false));
        }
    }
    /** Caller must establish a safe resolution first; this method does not determine outcome. */
    @Override public void removeResolved(UUID expected) throws Exception {
        synchronized (LOCK) {
            PendingDecision current = load();
            if (current == null || expected == null || !expected.equals(current.requestId))
                throw new IllegalStateException("Journal request mismatch");
            file.delete();
            if (readBytes() != null) throw new IllegalStateException("Journal removal failed");
        }
    }
    private byte[] readBytes() throws Exception {
        try (java.io.FileInputStream in = file.openRead()) {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[1024]; int count;
            while ((count = in.read(chunk)) != -1) {
                if (bytes.size() + count > PendingDecisionCodec.MAX_BYTES) throw new IllegalStateException("Journal too large");
                bytes.write(chunk, 0, count);
            }
            return bytes.toByteArray();
        } catch (FileNotFoundException e) {
            File base = file.getBaseFile();
            if (base.exists() || new File(base.getPath() + ".bak").exists() || new File(base.getPath() + ".new").exists()) throw e;
            return null;
        }
    }
    private SecretKey key(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore"); store.load(null);
        java.security.Key existing = store.getKey(KEY, null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        if (existing != null || !create) throw new IllegalStateException("Journal key unavailable");
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build());
        return generator.generateKey();
    }
}
