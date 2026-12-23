package app.exteraless.backup;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.Intent;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LaunchActivity;

import java.util.List;

import app.exteraless.orbit.OrbitBackup;
import app.exteraless.orbit.OrbitBackup.Status;
import app.exteraless.privacy.BotAccountRouter;
import tw.nekomimi.nekogram.helpers.AppRestartHelper;

/** What a person can do with the cloud backup, with the questions and answers shown on the way. */
public final class BackupActions {

    public enum State {
        IDLE,
        SAVING,
        RESTORING,
        DELETING
    }

    public interface Listener {
        void onStateChanged(State state);

        /** The cloud copy was saved or deleted, and this is what is there now. */
        void onResult(OrbitBackup.Result result);

        /**
         * There is a copy from another device in the way of saving.
         *
         * @return true when the screen asks what to do by itself
         */
        default boolean onForeign(OrbitBackup.Result result) {
            return false;
        }
    }

    private final BaseFragment fragment;
    private final Listener listener;

    public BackupActions(BaseFragment fragment, Listener listener) {
        this.fragment = fragment;
        this.listener = listener;
    }

    public static String formatDate(long date) {
        return date > 0 ? LocaleController.formatDateTime(date / 1000, true) : getString(R.string.CloudConfigSyncDateNever);
    }

    public void showError(int title, OrbitBackup.Result result) {
        if (!BulletinFactory.canShowBulletin(fragment)) {
            return;
        }
        int reason = result == null ? 0
                : result.status == Status.NEWER_FORMAT ? R.string.OECloudNewerFormat
                : result.status == Status.TOO_LARGE ? R.string.OECloudTooLarge
                : result.status == Status.FAILED ? R.string.OECloudUnavailable : 0;
        if (reason == 0) {
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, getString(title)).show();
        } else {
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, getString(title), getString(reason)).show();
        }
    }

    private void showDone(int text) {
        if (BulletinFactory.canShowBulletin(fragment)) {
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.done, getString(text)).show();
        }
    }

    /** A copy from another device must not be overwritten by the first change here. Canceling leaves auto-save as it is. */
    public void askWhatToKeep(OrbitBackup.Result foreign) {
        if (fragment.getParentActivity() == null) {
            return;
        }
        fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider())
                .setTitle(getString(R.string.OECloudFoundTitle))
                .setMessage(LocaleController.formatString(R.string.OECloudFoundText, formatDate(foreign.updatedAt)))
                .setPositiveButton(getString(R.string.OECloudRestoreAction), (dialog, which) -> restore(true))
                .setNegativeButton(getString(R.string.OECloudReplaceAction), (dialog, which) -> {
                    CloudBackup.setAutoSync(true);
                    save(true);
                })
                .setNeutralButton(getString(R.string.Cancel), null)
                .create());
    }

    public void chooseAccount() {
        if (fragment.getParentActivity() == null) {
            return;
        }
        List<Integer> accounts = CloudBackup.accounts();
        CharSequence[] names = new CharSequence[accounts.size()];
        int[] icons = new int[accounts.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = BotAccountRouter.accountName(accounts.get(i));
            icons[i] = R.drawable.msg_openprofile;
        }
        fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider())
                .setTitle(getString(R.string.OECloudAccount))
                .setItems(names, icons, (dialog, which) -> {
                    if (accounts.get(which) == CloudBackup.account()) {
                        return;
                    }
                    CloudBackup.setAccount(accounts.get(which));
                    // The other account may hold a copy from another device
                    CloudBackup.setAutoSync(false);
                })
                .setNegativeButton(getString(R.string.Cancel), null)
                .create());
    }

    public void save() {
        save(false);
    }

    /** Saves even if the copy comes from another device. Only after the person chose to. */
    public void replace() {
        save(true);
    }

    private void save(boolean replace) {
        listener.onStateChanged(State.SAVING);
        CloudBackup.upload(replace, result -> {
            listener.onStateChanged(State.IDLE);
            if (result != null && result.status == Status.OK) {
                listener.onResult(result);
                showDone(R.string.OECloudUploaded);
            } else if (result != null && result.status == Status.FOREIGN) {
                if (!listener.onForeign(result)) {
                    confirmReplace();
                }
            } else {
                showError(R.string.CloudConfigSyncFailed, result);
            }
        });
    }

    private void confirmReplace() {
        if (fragment.getParentActivity() == null) {
            return;
        }
        fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider())
                .setTitle(getString(R.string.OECloudUpload))
                .setMessage(getString(R.string.OECloudReplaceConfirm))
                .setPositiveButton(getString(R.string.OECloudReplaceAction), (dialog, which) -> save(true))
                .setNegativeButton(getString(R.string.Cancel), null)
                .create());
    }

    public void askAndRestore() {
        if (fragment.getParentActivity() == null) {
            return;
        }
        fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider())
                .setTitle(getString(R.string.OECloudRestore))
                .setMessage(getString(R.string.OECloudRestoreConfirm))
                .setPositiveButton(getString(R.string.OECloudRestoreAction), (dialog, which) -> restore(false))
                .setNegativeButton(getString(R.string.Cancel), null)
                .create());
    }

    private void restore(boolean turnOnAutoSync) {
        listener.onStateChanged(State.RESTORING);
        CloudBackup.restore(result -> {
            listener.onStateChanged(State.IDLE);
            if (result == null || result.status != Status.OK) {
                showError(R.string.CloudConfigRestoreFailed, result);
                return;
            }
            if (turnOnAutoSync) {
                CloudBackup.setAutoSync(true);
            }
            Context context = fragment.getParentActivity();
            if (context != null) {
                AppRestartHelper.triggerRebirth(context, new Intent(context, LaunchActivity.class));
            }
        });
    }

    public void askAndDelete() {
        if (fragment.getParentActivity() == null) {
            return;
        }
        fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider())
                .setTitle(getString(R.string.OECloudClear))
                .setMessage(getString(R.string.OECloudClearConfirm))
                .setPositiveButton(getString(R.string.OECloudClearAction), (dialog, which) -> delete())
                .setNegativeButton(getString(R.string.Cancel), null)
                .makeRed(AlertDialog.BUTTON_POSITIVE)
                .create());
    }

    private void delete() {
        listener.onStateChanged(State.DELETING);
        CloudBackup.delete(result -> {
            listener.onStateChanged(State.IDLE);
            if (result != null && result.status == Status.EMPTY) {
                listener.onResult(result);
                showDone(R.string.DeleteCloudBackupSuccess);
            } else {
                showError(R.string.DeleteCloudBackupFailed, result);
            }
        });
    }
}
