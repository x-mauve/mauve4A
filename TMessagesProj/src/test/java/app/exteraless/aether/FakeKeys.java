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
        return keys.get(userId);
    }

    @Override
    public void delete(long userId) {
        keys.remove(userId);
    }
}
