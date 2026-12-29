package app.exteraless.keyring;

/** The card on top of the page. */
public enum KeyringWarning {
    NONE,
    /** Never had phrases, and nothing to protect them with. */
    NO_SCREEN_LOCK,
    /** The phrases are lost, and there is still no screen lock. */
    LOCK_REMOVED,
    /** The phrases are lost, and there is a screen lock again. */
    SAVE_AGAIN
}
