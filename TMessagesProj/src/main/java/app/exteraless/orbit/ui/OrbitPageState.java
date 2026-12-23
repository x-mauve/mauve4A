package app.exteraless.orbit.ui;

import app.exteraless.orbit.OrbitBackup;

/** What the Orbit page is about right now. The first one that fits wins. */
public enum OrbitPageState {
    /** Below the minimum version. */
    OUTDATED,
    /** The account isn't connected. */
    FIRST_LAUNCH,
    NO_CONNECTION,
    /** Switched off on the server. */
    BACKUP_OFF,
    CHECKING,
    /** The copy was made by a newer mauve. */
    NEWER_FORMAT,
    /** The person wants to save here, but the copy comes from another device. */
    CONFLICT,
    SAVED_ELSEWHERE,
    EMPTY,
    SAVED;

    /**
     * @param cloud    the last answer about the copy, null while waiting for the first one
     * @param own      the copy is the one this device wrote or restored last
     * @param claiming see CloudBackup.isClaiming()
     */
    static OrbitPageState select(boolean belowMinimum, boolean connected, boolean hasConfig,
                                 boolean backupOn, OrbitBackup.Status cloud, boolean own, boolean claiming) {
        if (belowMinimum) {
            return OUTDATED;
        }
        if (!connected) {
            return FIRST_LAUNCH;
        }
        if (!hasConfig || backupOn && cloud == OrbitBackup.Status.FAILED) {
            return NO_CONNECTION;
        }
        if (!backupOn) {
            return BACKUP_OFF;
        }
        if (cloud == null) {
            return CHECKING;
        }
        switch (cloud) {
            case NEWER_FORMAT:
                return NEWER_FORMAT;
            case EMPTY:
                return EMPTY;
            default:
                return own ? SAVED : claiming ? CONFLICT : SAVED_ELSEWHERE;
        }
    }
}
