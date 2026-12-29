package app.exteraless.keyring;

/** How long one confirmation lasts. The order is the one of the slider. */
public enum KeyringConfirm {
    EVERY_TIME(0),
    MINUTE(60_000),
    FIVE_MINUTES(300_000),
    FIFTEEN_MINUTES(900_000),
    HOUR(3_600_000),
    UNTIL_RESTART(Long.MAX_VALUE);

    public final long duration;

    KeyringConfirm(long duration) {
        this.duration = duration;
    }
}
