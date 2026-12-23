package app.exteraless.orbit;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;

import app.exteraless.backup.CloudBackup;
import app.exteraless.badges.ClientMarkSync;

/** Connects a Telegram account to Orbit and disconnects it. UI thread in and out. */
public final class OrbitConnector {

    public enum Outcome {
        CONNECTED,
        /** Orbit didn't answer, or asked to come back later. */
        UNREACHABLE,
        /** This version of mauve is no longer supported. */
        OUTDATED,
        /** Telegram or the bot didn't confirm the account. */
        LOGIN_FAILED
    }

    /** What to do with the backup right after connecting. */
    public enum BackupStep {
        NOTHING,
        SAVE,
        /** Another device made the copy: let the person choose which settings to keep. */
        ASK
    }

    private OrbitConnector() {
    }

    public static void connect(int account, Utilities.Callback<Outcome> callback) {
        if (Orbit.config() != null) {
            login(account, callback);
            return;
        }
        Orbit.refreshNow(success -> {
            if (success) {
                login(account, callback);
            } else {
                callback.run(Outcome.UNREACHABLE);
            }
        });
    }

    private static void login(int account, Utilities.Callback<Outcome> callback) {
        if (Orbit.isBelowMinimumVersion()) {
            callback.run(Outcome.OUTDATED);
            return;
        }
        long userId = UserConfig.getInstance(account).getClientUserId();
        Orbit.execute(() -> {
            Outcome result = Outcome.LOGIN_FAILED;
            try {
                result = OrbitAccounts.connect(account, userId);
            } catch (Exception e) {
                FileLog.e(e);
            }
            Outcome outcome = result;
            AndroidUtilities.runOnUIThread(() -> {
                if (outcome == Outcome.CONNECTED) {
                    Orbit.notifyStateChanged();
                    ClientMarkSync.checkAll();
                }
                callback.run(outcome);
            });
        });
    }

    /** @param answer what Orbit said to the login, null when it was never asked */
    static Outcome whyLoginFailed(OrbitHttp.Response answer) {
        boolean unavailable = answer != null && (answer.status == 0 || answer.status == 429 || answer.status >= 500);
        return unavailable ? Outcome.UNREACHABLE : Outcome.LOGIN_FAILED;
    }

    /** Hides the mark and ends the connection; the backup stays. False when Orbit didn't confirm, and nothing changed then. */
    public static void disconnect(int account, Utilities.Callback<Boolean> callback) {
        CloudBackup.disconnectAccount(account, success -> {
            Orbit.notifyStateChanged();
            callback.run(success);
        });
    }

    /**
     * @param firstAccount no other account on this device was connected before
     * @param ownCopy      the cloud copy is the one this device wrote or restored last
     */
    public static BackupStep backupStep(boolean firstAccount, boolean autoSave, OrbitBackup.Status cloud, boolean ownCopy) {
        if (!firstAccount || !autoSave) {
            return BackupStep.NOTHING;
        }
        if (cloud == OrbitBackup.Status.EMPTY) {
            return BackupStep.SAVE;
        }
        if (cloud == OrbitBackup.Status.OK) {
            return ownCopy ? BackupStep.SAVE : BackupStep.ASK;
        }
        return BackupStep.NOTHING;
    }
}
