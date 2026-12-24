package app.exteraless.aether;

/** Why connecting failed. */
public enum AetherFailure {
    /** The code ran out before Aether got it. */
    EXPIRED,
    UNREACHABLE,
    /** Telegram didn't take the message to the bot. */
    NOT_DELIVERED
}
