package app.exteraless.keyring;

import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyPermanentlyInvalidatedException;
import android.security.keystore.KeyProperties;
import android.security.keystore.UserNotAuthenticatedException;

import com.google.gson.JsonObject;

import org.telegram.messenger.FileLog;

import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.spec.GCMParameterSpec;

import app.exteraless.aether.AetherKeyStore;
import okio.ByteString;

/** The wrapping key that the screen lock guards. Not on the UI thread. */
final class ScreenLockKey {

    static final int TAG_BITS = 128;

    private static final String PREFIX = "mauve_keyring_lock_";
    private static final String PROVIDER = "AndroidKeyStore";
    private static final String KIND = "screen";
    /** How long the key works after the credential screen of Android 7 to 10, which can't confirm a single use. */
    private static final int VALID_SECONDS = 10;

    /** A cipher to confirm. Below Android 11 it is null and made after the confirmation. */
    record Request(String alias, Cipher cipher, JsonObject wrapped) {
        @Override
        public String toString() {
            return "Request";
        }
    }

    /** Makes a new key. The caller deletes it when it isn't used in the end. */
    Request toWrap() throws GeneralSecurityException {
        String alias = PREFIX + UUID.randomUUID();
        KeyGenParameterSpec.Builder spec = spec(alias).setUserAuthenticationRequired(true);
        if (confirmsEachUse()) {
            spec.setUserAuthenticationParameters(0,
                    KeyProperties.AUTH_BIOMETRIC_STRONG | KeyProperties.AUTH_DEVICE_CREDENTIAL);
        } else {
            spec.setUserAuthenticationValidityDurationSeconds(VALID_SECONDS);
        }
        generate(spec);
        if (!confirmsEachUse()) {
            return new Request(alias, null, null);
        }
        try {
            return new Request(alias, checked(() -> toEncrypt(alias)), null);
        } catch (GeneralSecurityException e) {
            delete(alias);
            throw e;
        }
    }

    /** Also finds out whether the key still works, which needs no confirmation. */
    Request toUnwrap(JsonObject wrapped) throws LockLostException, GeneralSecurityException {
        String alias = checked(() -> wrapped.get("alias").getAsString());
        try {
            Cipher cipher = checked(() -> toDecrypt(alias, wrapped));
            return new Request(alias, confirmsEachUse() ? cipher : null, wrapped);
        } catch (UserNotAuthenticatedException e) {
            if (confirmsEachUse()) {
                throw e;
            }
            return new Request(alias, null, wrapped);
        } catch (GeneralSecurityException e) {
            throw lostOr(alias, e);
        }
    }

    JsonObject wrap(Request confirmed, VaultKey key) throws GeneralSecurityException {
        return checked(() -> {
            Cipher cipher = confirmed.cipher != null ? confirmed.cipher : toEncrypt(confirmed.alias);
            JsonObject sealed = seal(cipher, key.bytes());
            JsonObject wrapped = new JsonObject();
            wrapped.addProperty("kind", KIND);
            wrapped.addProperty("alias", confirmed.alias);
            wrapped.add("n", sealed.get("n"));
            wrapped.add("d", sealed.get("d"));
            return wrapped;
        });
    }

    VaultKey unwrap(Request confirmed) throws VaultException, LockLostException, GeneralSecurityException {
        byte[] bytes;
        try {
            bytes = checked(() -> {
                Cipher cipher = confirmed.cipher != null ? confirmed.cipher
                        : toDecrypt(confirmed.alias, confirmed.wrapped);
                return cipher.doFinal(bytes(confirmed.wrapped, "d"));
            });
        } catch (AEADBadTagException e) {
            throw new VaultException();
        } catch (GeneralSecurityException e) {
            throw lostOr(confirmed.alias, e);
        }
        try {
            return VaultKey.of(bytes);
        } catch (IllegalArgumentException e) {
            throw new VaultException();
        }
    }

    /** False when Keystore can't tell. */
    boolean isLost(JsonObject wrapped) {
        try {
            toUnwrap(wrapped);
            return false;
        } catch (LockLostException e) {
            return true;
        } catch (GeneralSecurityException e) {
            log("check", e);
            return false;
        }
    }

    static void delete(String alias) {
        try {
            keyStore().deleteEntry(alias);
        } catch (Exception e) {
            log("delete", e);
        }
    }

    /** Leaves the keys of the rest of the app alone. */
    static void deleteAllBut(Set<String> aliases) {
        try {
            for (String alias : Collections.list(keyStore().aliases())) {
                if ((alias.startsWith(PREFIX) || alias.startsWith(KeystorePhoneKey.PREFIX)) && !aliases.contains(alias)) {
                    delete(alias);
                }
            }
        } catch (Exception e) {
            log("list", e);
        }
    }

    // ---------- Shared with KeystorePhoneKey ----------

    /** AES-256 in GCM. Keystore makes the nonce itself. */
    static KeyGenParameterSpec.Builder spec(String alias) {
        return new KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE);
    }

    static void generate(KeyGenParameterSpec.Builder spec) throws GeneralSecurityException {
        checked(() -> {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER);
            generator.init(spec.build());
            return AetherKeyStore.inEnglish(generator::generateKey);
        });
    }

    static Cipher cipher() throws GeneralSecurityException {
        return Cipher.getInstance("AES/GCM/NoPadding");
    }

    static KeyStore keyStore() throws Exception {
        KeyStore keyStore = KeyStore.getInstance(PROVIDER);
        keyStore.load(null);
        return keyStore;
    }

    /** As {@link Sealed} does, but with a nonce of Keystore. */
    static JsonObject seal(Cipher cipher, byte[] data) throws GeneralSecurityException {
        byte[] nonce = cipher.getIV();
        byte[] encrypted = cipher.doFinal(data);
        JsonObject sealed = new JsonObject();
        sealed.addProperty("n", ByteString.of(nonce).base64());
        sealed.addProperty("d", ByteString.of(encrypted).base64());
        return sealed;
    }

    static byte[] bytes(JsonObject from, String name) {
        return ByteString.decodeBase64(from.get(name).getAsString()).toByteArray();
    }

    /** Keystore also fails with runtime exceptions. To the caller they are the same: not now. */
    static <T> T checked(Callable<T> task) throws GeneralSecurityException {
        try {
            return task.call();
        } catch (GeneralSecurityException e) {
            throw e;
        } catch (Exception e) {
            throw new GeneralSecurityException(e.getClass().getName());
        }
    }

    // ---------- Is it lost ----------

    /** Thrown inside, when Keystore has no such key as far as it says. */
    private static final class NoKeyException extends GeneralSecurityException {
    }

    private static GeneralSecurityException lostOr(String alias, GeneralSecurityException e) throws LockLostException {
        if (e instanceof KeyPermanentlyInvalidatedException || e instanceof NoKeyException && isGone(alias)) {
            throw new LockLostException();
        }
        return e;
    }

    /**
     * Older versions of Android also say "no such key" when Keystore doesn't answer. So another key has
     * to be found at the same time, or nothing is known about this one.
     */
    private static boolean isGone(String alias) {
        KeystorePhoneKey other = new KeystorePhoneKey();
        String present = null;
        try {
            present = other.create();
            KeyStore keyStore = keyStore();
            return keyStore.getKey(present, null) != null
                    && keyStore.getKey(alias, null) == null
                    && keyStore.getKey(present, null) != null;
        } catch (Exception e) {
            log("look for", e);
            return false;
        } finally {
            if (present != null) {
                other.delete(present);
            }
        }
    }

    private static Cipher toEncrypt(String alias) throws Exception {
        Cipher cipher = cipher();
        cipher.init(Cipher.ENCRYPT_MODE, key(alias));
        return cipher;
    }

    private static Cipher toDecrypt(String alias, JsonObject wrapped) throws Exception {
        Key key = key(alias);
        Cipher cipher = cipher();
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, bytes(wrapped, "n")));
        return cipher;
    }

    private static Key key(String alias) throws Exception {
        Key key = keyStore().getKey(alias, null);
        if (key == null) {
            throw new NoKeyException();
        }
        return key;
    }

    private static boolean confirmsEachUse() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R;
    }

    private static void log(String action, Exception e) {
        FileLog.e("keyring: can't " + action + " the key: " + e.getClass().getName());
    }
}
