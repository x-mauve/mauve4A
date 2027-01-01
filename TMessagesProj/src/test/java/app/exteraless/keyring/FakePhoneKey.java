package app.exteraless.keyring;

import com.google.gson.JsonObject;

import java.security.GeneralSecurityException;
import java.security.ProviderException;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Keys in memory instead of Android Keystore. */
final class FakePhoneKey implements PhoneKey {

    final Map<String, byte[]> keys = new HashMap<>();
    boolean failsToWrap;
    boolean failsForAMoment;

    private final SecureRandom random = new SecureRandom();

    @Override
    public String create() {
        String alias = UUID.randomUUID().toString();
        byte[] key = new byte[32];
        random.nextBytes(key);
        keys.put(alias, key);
        return alias;
    }

    @Override
    public JsonObject wrap(String alias, byte[] data) throws GeneralSecurityException {
        if (failsToWrap) {
            throw new GeneralSecurityException("test");
        }
        return Sealed.seal(key(alias), data, "phone", random);
    }

    @Override
    public byte[] unwrap(String alias, JsonObject wrapped) throws GeneralSecurityException {
        if (failsForAMoment) {
            throw new ProviderException("test");
        }
        try {
            return Sealed.open(key(alias), wrapped, "phone");
        } catch (VaultException e) {
            throw new GeneralSecurityException("test");
        }
    }

    @Override
    public void delete(String alias) {
        keys.remove(alias);
    }

    private byte[] key(String alias) throws GeneralSecurityException {
        byte[] key = keys.get(alias);
        if (key == null) {
            throw new GeneralSecurityException("test");
        }
        return key;
    }
}
