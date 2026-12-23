package app.exteraless.backup;

import app.exteraless.orbit.OrbitBackup;

/** One device at a time saves by itself. */
final class BackupLead {

    private BackupLead() {
    }

    /**
     * Whether auto-save here ends because another device has updated the copy.
     *
     * @param claiming the person has just asked to save from this device, so they choose which settings to keep
     */
    static boolean stopsHere(boolean autoSave, boolean claiming, OrbitBackup.Status status, boolean own) {
        return autoSave && !claiming && !own
                && (status == OrbitBackup.Status.OK || status == OrbitBackup.Status.FOREIGN);
    }
}
