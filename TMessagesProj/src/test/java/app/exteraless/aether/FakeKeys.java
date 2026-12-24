package app.exteraless.aether;

import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/** Keys in memory: unit tests have no Android Keystore. */
final class FakeKeys implements AetherKeys {

    private final Map<Long, PrivateKey> keys = new HashMap<>();
    /** By handle. */
    final Map<String, PrivateKey> aside = new HashMap<>();
    private int handles;
    /** The keys are there, but Keystore fails to read them. */
    boolean unreadable;

    @Override
    public String create(long userId) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            KeyPair pair = generator.generateKeyPair();
            keys.put(userId, pair.getPrivate());
            return Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
        } catch (GeneralSecurityException e) {
            throw new AssertionError(e);
        }
    }

    @Override
    public PrivateKey get(long userId) {
        return unreadable ? null : keys.get(userId);
    }

    @Override
    public void delete(long userId) {
        keys.remove(userId);
    }

    @Override
    public String setAside(long userId) {
        PrivateKey key = keys.remove(userId);
        if (key == null) {
            return null;
        }
        String handle = "key" + handles++;
        aside.put(handle, key);
        return handle;
    }

    @Override
    public PrivateKey aside(String handle) {
        return unreadable ? null : aside.get(handle);
    }

    @Override
    public boolean isLost(String handle) {
        return !aside.containsKey(handle);
    }

    @Override
    public void deleteAside(String handle) {
        aside.remove(handle);
    }
}
