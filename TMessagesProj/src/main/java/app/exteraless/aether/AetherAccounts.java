package app.exteraless.aether;

/** The state of every Telegram account of this phone in Aether. */
public final class AetherAccounts {

    private static final AetherAccounts instance = new AetherAccounts();

    private AetherAccounts() {
    }

    public static AetherAccounts get() {
        return instance;
    }

    public AetherState state(long userId) {
        return AetherState.NOT_CONNECTED;
    }

    /** Why the state is {@link AetherState#FAILED}, null when it isn't or nobody knows anymore. */
    public AetherFailure failure(long userId) {
        return null;
    }
}
