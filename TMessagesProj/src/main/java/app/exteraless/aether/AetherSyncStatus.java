package app.exteraless.aether;

/** How fresh the deleted messages of an account are. */
public final class AetherSyncStatus {

    public enum Kind {
        /** The first pass after connecting. */
        FIRST,
        SYNCING,
        FRESH,
        OFFLINE,
        /** The account isn't connected, so nothing is asked. */
        STOPPED
    }

    public final Kind kind;
    /** Unix seconds, 0 for never. */
    public final long lastSuccessAt;

    private AetherSyncStatus(Kind kind, long lastSuccessAt) {
        this.kind = kind;
        this.lastSuccessAt = lastSuccessAt;
    }

    /** @param failed the last pass, whether another one is running now or not */
    static AetherSyncStatus of(boolean active, boolean running, boolean failed, AetherCache.SyncState state) {
        return new AetherSyncStatus(kind(active, running, failed, state.firstPassDone), state.lastSuccessAt);
    }

    private static Kind kind(boolean active, boolean running, boolean failed, boolean firstPassDone) {
        if (!active) {
            return Kind.STOPPED;
        }
        if (failed && !running) {
            return Kind.OFFLINE;
        }
        if (!firstPassDone) {
            return Kind.FIRST;
        }
        return running ? Kind.SYNCING : Kind.FRESH;
    }
}
