package app.exteraless.keyring;

import com.google.gson.JsonObject;

import java.security.GeneralSecurityException;
import java.security.Key;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;

/** {@link PhoneKey} in Android Keystore. Not on the UI thread. */
final class KeystorePhoneKey implements PhoneKey {

    static final String PREFIX = "mauve_keyring_phone_";

    @Override
    public String create() throws GeneralSecurityException {
        String alias = PREFIX + UUID.randomUUID();
        ScreenLockKey.generate(ScreenLockKey.spec(alias));
        return alias;
    }

    @Override
    public JsonObject wrap(String alias, byte[] data) throws GeneralSecurityException {
        return ScreenLockKey.checked(() -> {
            Cipher cipher = ScreenLockKey.cipher();
            cipher.init(Cipher.ENCRYPT_MODE, key(alias));
            return ScreenLockKey.seal(cipher, data);
        });
    }

    @Override
    public byte[] unwrap(String alias, JsonObject wrapped) throws GeneralSecurityException {
        return ScreenLockKey.checked(() -> {
            Cipher cipher = ScreenLockKey.cipher();
            cipher.init(Cipher.DECRYPT_MODE, key(alias),
                    new GCMParameterSpec(ScreenLockKey.TAG_BITS, ScreenLockKey.bytes(wrapped, "n")));
            return cipher.doFinal(ScreenLockKey.bytes(wrapped, "d"));
        });
    }

    @Override
    public void delete(String alias) {
        ScreenLockKey.delete(alias);
    }

    private static Key key(String alias) throws Exception {
        Key key = ScreenLockKey.keyStore().getKey(alias, null);
        if (key == null) {
            throw new GeneralSecurityException("no key");
        }
        return key;
    }
}
