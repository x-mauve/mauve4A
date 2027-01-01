package app.exteraless.keyring;

import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import okio.ByteString;

/** AES-GCM as two fields of a JSON object: "n" is the nonce, "d" the data with the tag. */
final class Sealed {

    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private Sealed() {
    }

    /** {@code context} isn't secret and isn't stored: opening needs the same one. */
    static JsonObject seal(byte[] key, byte[] data, String context, SecureRandom random) {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        byte[] encrypted;
        try {
            encrypted = cipher(Cipher.ENCRYPT_MODE, key, nonce, context).doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("can't encrypt: " + e.getClass().getSimpleName());
        }
        JsonObject sealed = new JsonObject();
        sealed.addProperty("n", ByteString.of(nonce).base64());
        sealed.addProperty("d", ByteString.of(encrypted).base64());
        return sealed;
    }

    static byte[] open(byte[] key, JsonObject sealed, String context) throws VaultException {
        try {
            byte[] nonce = ByteString.decodeBase64(sealed.get("n").getAsString()).toByteArray();
            byte[] encrypted = ByteString.decodeBase64(sealed.get("d").getAsString()).toByteArray();
            if (nonce.length != NONCE_BYTES) {
                throw new VaultException();
            }
            return cipher(Cipher.DECRYPT_MODE, key, nonce, context).doFinal(encrypted);
        } catch (GeneralSecurityException | RuntimeException e) {
            // A record of another shape is changed data too
            throw new VaultException();
        }
    }

    private static Cipher cipher(int mode, byte[] key, byte[] nonce, String context) throws GeneralSecurityException {
        // A shorter key would quietly turn AES-256 into AES-128
        if (key.length != KEY_BYTES) {
            throw new GeneralSecurityException("wrong length of the key");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
        return cipher;
    }
}
