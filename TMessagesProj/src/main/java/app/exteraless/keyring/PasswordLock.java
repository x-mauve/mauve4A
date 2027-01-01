package app.exteraless.keyring;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Arrays;

import okio.ByteString;

/**
 * Wraps the vault key with a master password, and the result with a key of the phone, so a
 * copied file can't be guessed elsewhere. The caller wipes the passwords it passes.
 */
final class PasswordLock {

    static final int MIN_LENGTH = 8;
    static final int ITERATIONS = 210_000;

    private static final int MIN_ITERATIONS = 100_000;
    private static final int SALT_BYTES = 16;
    private static final int DERIVED_BYTES = 64;
    private static final int KEY_BYTES = 32;
    private static final String KIND = "password";
    private static final String KDF = "pbkdf2-sha512";
    private static final String CONTEXT = "mauve.keyring.v1|password";

    /** PBKDF2-HMAC-SHA512 with a result of 64 bytes. */
    interface Kdf {
        byte[] derive(byte[] password, byte[] salt, int iterations);
    }

    private final Kdf kdf;
    private final PhoneKey phoneKey;
    private final SecureRandom random;

    PasswordLock(Kdf kdf, PhoneKey phoneKey, SecureRandom random) {
        this.kdf = kdf;
        this.phoneKey = phoneKey;
        this.random = random;
    }

    /** Counts characters of the form that is used, not UTF-16 units. */
    static boolean isLongEnough(CharSequence password) {
        CharSequence normalized = normalize(password);
        return Character.codePointCount(normalized, 0, normalized.length()) >= MIN_LENGTH;
    }

    JsonObject wrap(char[] password, VaultKey key) throws GeneralSecurityException {
        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        JsonObject inner;
        byte[] passwordKey = derive(password, salt, ITERATIONS);
        try {
            inner = Sealed.seal(passwordKey, key.bytes(), CONTEXT, random);
        } finally {
            Arrays.fill(passwordKey, (byte) 0);
        }

        String alias = phoneKey.create();
        JsonObject wrapped = null;
        try {
            byte[] data = inner.toString().getBytes(StandardCharsets.UTF_8);
            JsonObject outer = phoneKey.wrap(alias, data);
            // A Keystore that wraps badly would lock the vault for good, and only the next use would show it
            if (!Arrays.equals(data, phoneKey.unwrap(alias, outer))) {
                throw new GeneralSecurityException("can't be used");
            }
            JsonObject result = new JsonObject();
            result.addProperty("kind", KIND);
            result.addProperty("kdf", KDF);
            result.addProperty("iterations", ITERATIONS);
            result.addProperty("salt", ByteString.of(salt).base64());
            result.addProperty("alias", alias);
            result.add("n", outer.get("n"));
            result.add("d", outer.get("d"));
            wrapped = result;
        } finally {
            if (wrapped == null) {
                phoneKey.delete(alias);
            }
        }
        return wrapped;
    }

    /**
     * @throws VaultException           the password is wrong
     * @throws GeneralSecurityException the password wasn't checked: the key of the phone is gone, the file was
     *                                  changed, or something failed for now. No reason to delete the vault
     */
    VaultKey unwrap(char[] password, JsonObject wrapped) throws VaultException, GeneralSecurityException {
        int iterations;
        byte[] salt;
        String alias;
        try {
            iterations = wrapped.get("iterations").getAsInt();
            salt = ByteString.decodeBase64(wrapped.get("salt").getAsString()).toByteArray();
            alias = wrapped.get("alias").getAsString();
            if (!KDF.equals(wrapped.get("kdf").getAsString()) || iterations < MIN_ITERATIONS
                    || salt.length < SALT_BYTES) {
                throw new GeneralSecurityException("can't be used");
            }
        } catch (RuntimeException e) {
            // The message may quote the file
            throw new GeneralSecurityException("can't be used");
        }

        JsonObject outer = new JsonObject();
        outer.add("n", wrapped.get("n"));
        outer.add("d", wrapped.get("d"));
        // Outside of any catch: a Keystore that fails for a moment must not look like a lost key
        byte[] unwrapped = phoneKey.unwrap(alias, outer);
        JsonObject inner;
        try {
            inner = JsonParser.parseString(new String(unwrapped, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new GeneralSecurityException("can't be used");
        }

        byte[] passwordKey = derive(password, salt, iterations);
        try {
            return VaultKey.of(Sealed.open(passwordKey, inner, CONTEXT));
        } finally {
            Arrays.fill(passwordKey, (byte) 0);
        }
    }

    private byte[] derive(char[] password, byte[] salt, int iterations) throws GeneralSecurityException {
        byte[] bytes = KeyringPhrase.encode(normalize(CharBuffer.wrap(password)));
        byte[] derived = null;
        try {
            derived = kdf.derive(bytes, salt, iterations);
            // The native one doesn't report a failure, it leaves zeros: anyone could open such a vault
            if (derived == null || derived.length != DERIVED_BYTES
                    || MessageDigest.isEqual(derived, new byte[DERIVED_BYTES])) {
                throw new GeneralSecurityException("can't derive a key");
            }
            return Arrays.copyOf(derived, KEY_BYTES);
        } finally {
            Arrays.fill(bytes, (byte) 0);
            if (derived != null) {
                Arrays.fill(derived, (byte) 0);
            }
        }
    }

    private static CharSequence normalize(CharSequence password) {
        // Normalizing makes a String, so don't when there is nothing to change
        return Normalizer.isNormalized(password, Normalizer.Form.NFC) ? password
                : Normalizer.normalize(password, Normalizer.Form.NFC);
    }
}
