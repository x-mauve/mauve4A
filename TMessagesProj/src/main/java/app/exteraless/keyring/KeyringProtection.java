package app.exteraless.keyring;

/** What opens the vault. {@code NONE} means there is no vault yet. */
public enum KeyringProtection {
    NONE,
    SCREEN_LOCK,
    MASTER_PASSWORD
}
