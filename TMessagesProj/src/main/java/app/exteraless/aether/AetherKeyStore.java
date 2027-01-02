package app.exteraless.aether;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import org.telegram.messenger.FileLog;

import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Callable;

import okio.ByteString;

/** Keeps the keys in Android Keystore, which never gives the private half away. */
public final class AetherKeyStore implements AetherKeys {

    private static final String PROVIDER = "AndroidKeyStore";
    private static final String ALIAS_PREFIX = "mauve_aether_native_";
    /** Keystore can't rename a key, so the current one of an account is remembered here. */
    private static final String KEY_ALIAS = "key_";

    private final SharedPreferences preferences;

    AetherKeyStore(SharedPreferences preferences) {
        this.preferences = preferences;
    }

    @Override
    public String create(long userId) {
        delete(userId);
        String alias = ALIAS_PREFIX + userId + '_' + UUID.randomUUID();
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, PROVIDER);
            // No user authentication: the feed signs in the background
            generator.initialize(new KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .build());
            String publicKey = ByteString.of(inEnglish(generator::generateKeyPair).getPublic().getEncoded()).base64();
            preferences.edit().putString(KEY_ALIAS + userId, alias).apply();
            return publicKey;
        } catch (Exception e) {
            log("create", e);
            return null;
        }
    }

    @Override
    public PrivateKey get(long userId) {
        return aside(alias(userId));
    }

    @Override
    public void delete(long userId) {
        String alias = setAside(userId);
        if (alias != null) {
            deleteAside(alias);
        }
    }

    @Override
    public String setAside(long userId) {
        String alias = alias(userId);
        if (alias != null) {
            preferences.edit().remove(KEY_ALIAS + userId).apply();
        }
        return alias;
    }

    @Override
    public PrivateKey aside(String alias) {
        if (alias == null) {
            return null;
        }
        try {
            return (PrivateKey) keyStore().getKey(alias, null);
        } catch (Exception e) {
            log("read", e);
            return null;
        }
    }

    @Override
    public boolean isLost(String alias) {
        try {
            return !keyStore().containsAlias(alias);
        } catch (Exception e) {
            log("find", e);
            return false;
        }
    }

    @Override
    public void deleteAside(String alias) {
        try {
            keyStore().deleteEntry(alias);
        } catch (Exception e) {
            log("delete", e);
        }
    }

    /**
     * Android Keystore puts a certificate next to the key, and older versions write its dates with the
     * digits of the current language. Persian or Arabic ones make it fail.
     */
    public static synchronized <T> T inEnglish(Callable<T> task) throws Exception {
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

    private String alias(long userId) {
        return preferences.getString(KEY_ALIAS + userId, null);
    }

    // The message may name the alias, and the alias has the account's ID
    private static void log(String action, Exception e) {
        FileLog.e("aether: can't " + action + " the key: " + e.getClass().getName());
    }
}
