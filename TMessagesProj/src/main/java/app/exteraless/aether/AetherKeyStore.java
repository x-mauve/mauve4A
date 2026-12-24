package app.exteraless.aether;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import org.telegram.messenger.FileLog;

import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Locale;
import java.util.concurrent.Callable;

import okio.ByteString;

/** Keeps the keys in Android Keystore, which never gives the private half away. */
final class AetherKeyStore implements AetherKeys {

    private static final String PROVIDER = "AndroidKeyStore";
    private static final String ALIAS_PREFIX = "mauve_aether_native_";

    @Override
    public String create(long userId) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, PROVIDER);
            // No user authentication: the feed signs in the background
            generator.initialize(new KeyGenParameterSpec.Builder(alias(userId), KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .build());
            return ByteString.of(inEnglish(generator::generateKeyPair).getPublic().getEncoded()).base64();
        } catch (Exception e) {
            log("create", e);
            return null;
        }
    }

    @Override
    public PrivateKey get(long userId) {
        try {
            return (PrivateKey) keyStore().getKey(alias(userId), null);
        } catch (Exception e) {
            log("read", e);
            return null;
        }
    }

    @Override
    public void delete(long userId) {
        try {
            keyStore().deleteEntry(alias(userId));
        } catch (Exception e) {
            log("delete", e);
        }
    }

    /**
     * Android Keystore puts a certificate next to the key, and older versions write its dates with the
     * digits of the current language. Persian or Arabic ones make it fail.
     */
    static synchronized <T> T inEnglish(Callable<T> task) throws Exception {
        Locale locale = Locale.getDefault();
        Locale.setDefault(Locale.ENGLISH);
        try {
            return task.call();
        } finally {
            Locale.setDefault(locale);
        }
    }

    private static KeyStore keyStore() throws Exception {
        KeyStore keyStore = KeyStore.getInstance(PROVIDER);
        keyStore.load(null);
        return keyStore;
    }

    private static String alias(long userId) {
        return ALIAS_PREFIX + userId;
    }

    // The message may name the alias, and the alias has the account's ID
    private static void log(String action, Exception e) {
        FileLog.e("aether: can't " + action + " the key: " + e.getClass().getName());
    }
}
