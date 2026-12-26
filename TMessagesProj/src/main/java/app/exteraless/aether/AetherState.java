package app.exteraless.aether;

/** What Aether knows about an account of this phone. */
public enum AetherState {
    /** No key on this phone. */
    NOT_CONNECTED,
    CONNECTING,
    FAILED,
    BOT_BLOCKED,
    /** The server no longer speaks the API of this version. */
    UPDATE_NEEDED,
    NO_ACCOUNT,
    /** The bot isn't connected to Telegram Business. Not about the network, which never changes the state. */
    NO_CONNECTION,
    BLOCKED,
    DEVICE_LIMIT,
    REVOKED,
    CONNECTED
}
