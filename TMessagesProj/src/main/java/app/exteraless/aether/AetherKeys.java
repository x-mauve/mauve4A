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

    /** Null when there is none, for example after a restore on another phone, and when it can't be read right now. */
    PrivateKey get(long userId);

    void delete(long userId);

    /**
     * Makes room for a new key and keeps the old one.
     *
     * @return what the old key is found by from now on; null when there is none
     */
    String setAside(long userId);

    /** Null when there is none, and when it can't be read right now, see {@link #isLost}. */
    PrivateKey aside(String handle);

    /** Whether there is surely no such key anymore. */
    boolean isLost(String handle);

    void deleteAside(String handle);
}
