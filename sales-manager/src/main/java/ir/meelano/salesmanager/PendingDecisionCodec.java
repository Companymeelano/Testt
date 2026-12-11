package ir.meelano.salesmanager;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Versioned, authenticated ciphertext; never log encoded or decrypted requests. */
final class PendingDecisionCodec {
    static final int MAX_BYTES = 8192;
    private static final byte[] AAD = "meelano.pending-decision.v1".getBytes(StandardCharsets.US_ASCII);
    private PendingDecisionCodec() { }
    static byte[] seal(PendingDecision r, SecretKey key) throws Exception {
        if (r == null || key == null) throw new IllegalArgumentException("Missing request or key");
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(payload)) {
            out.writeLong(r.requestId.getMostSignificantBits()); out.writeLong(r.requestId.getLeastSignificantBits());
            out.writeLong(r.prefactorId); out.write(r.hashCopy()); out.writeUTF(r.decision.name()); out.writeUTF(r.note);
            out.writeUTF(r.host); out.writeInt(r.port); out.writeUTF(r.database); out.writeUTF(r.user);
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key); cipher.updateAAD(AAD);
        byte[] iv = cipher.getIV();
        if (iv == null || iv.length != 12) throw new GeneralSecurityException("Unsupported nonce");
        byte[] encrypted = cipher.doFinal(payload.toByteArray());
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        result.write(1); result.write(iv); result.write(encrypted);
        if (result.size() > MAX_BYTES) throw new GeneralSecurityException("Request exceeds limit");
        return result.toByteArray();
    }
    static PendingDecision open(byte[] encoded, SecretKey key) throws Exception {
        if (encoded == null || key == null || encoded.length < 29 || encoded.length > MAX_BYTES || encoded[0] != 1)
            throw new GeneralSecurityException("Invalid encrypted request");
        byte[] iv = java.util.Arrays.copyOfRange(encoded, 1, 13);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv)); cipher.updateAAD(AAD);
        byte[] plaintext = cipher.doFinal(encoded, 13, encoded.length - 13);
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(plaintext))) {
            UUID uuid = new UUID(in.readLong(), in.readLong()); long id = in.readLong();
            byte[] hash = new byte[32]; in.readFully(hash);
            ManagerDecisionRepository.Decision decision = ManagerDecisionRepository.Decision.valueOf(in.readUTF());
            String note = in.readUTF(), host = in.readUTF(); int port = in.readInt();
            String database = in.readUTF(), user = in.readUTF();
            if (in.read() != -1) throw new GeneralSecurityException("Unexpected trailing content");
            return new PendingDecision(uuid, id, hash, decision, note, host, port, database, user);
        }
    }
}
