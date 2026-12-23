package app.exteraless.aether;

import java.security.PrivateKey;

/** The keys of this phone, one per Telegram account. */
interface AetherKeys {

    /**
     * Replaces the old key.
     *
     * @return the public half as a SubjectPublicKeyInfo in Base64; null when the phone can't make a key
     */
    String create(long userId);

    /** Null when there is none, for example after a restore on another phone. */
    PrivateKey get(long userId);

    void delete(long userId);
}
