package app.exteraless.orbit.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import com.exteragram.messenger.api.dto.BadgeDTO;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;

import app.exteraless.backup.CloudBackup;
import app.exteraless.badges.ClientMarkSync;
import app.exteraless.badges.OwnBadge;
import app.exteraless.orbit.Orbit;
import app.exteraless.orbit.OrbitAccounts;
import app.exteraless.orbit.OrbitBackup;
import app.exteraless.services.ui.ServiceRowCell;

/** Everything Orbit stores about the account that is open in the app, and a way to delete it. */
public class OrbitDataActivity extends OrbitListActivity {

    private static final int ITEM_BACKUP = 1;
    private static final int ITEM_MARK = 2;
    private static final int ITEM_BADGE = 3;
    private static final int ITEM_SIGN_IN = 4;

    /** Opened by a link or from the search, so the Orbit page isn't below. */
    private final boolean standalone;
    private OrbitDeleteView deleteView;
    /** What the server said about the copy of this account, null while waiting for the first answer. */
    private OrbitBackup.Result backup;
    private int checks;
    /** Closes by itself once the server answers. */
    private boolean deleting;

    public OrbitDataActivity() {
        this(false);
    }

    OrbitDataActivity(boolean standalone) {
        this.standalone = standalone;
    }

    @Override
    public boolean onFragmentCreate() {
        checkBackup();
        OwnBadge.refresh(getUserConfig().getClientUserId());
        return super.onFragmentCreate();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!isConnected()) {
            // The connection ended while the app was in the background
            AndroidUtilities.runOnUIThread(this::closeDisconnected);
            return;
        }
        // The mark may have been switched on the screen above
        update();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (!isConnected()) {
            closeDisconnected();
            return;
        }
        checkBackup();
        update();
    }

    private void checkBackup() {
        if (!isConnected()) {
            return;
        }
        int check = ++checks;
        CloudBackup.describe(currentAccount, result -> {
            if (check == checks) {
                backup = result != null ? result : OrbitBackup.Result.UNKNOWN;
                update();
            }
        });
    }

    @Override
    protected CharSequence title() {
        return getString(R.string.OEOrbitDataTitle);
    }

    @Override
    protected void createViews(Context context) {
        deleteView = new OrbitDeleteView(context, getResourceProvider(), this::askAndDelete);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        TLRPC.User user = getUserConfig().getCurrentUser();
        if (user == null) {
            return;
        }
        items.add(UItem.asShadow(LocaleController.formatString(R.string.OEOrbitDataText, UserObject.getUserName(user))));

        String size = backup != null && backup.dataBytes > 0 ? AndroidUtilities.formatFileSize(backup.dataBytes, true, false) : null;
        items.add(CloudBackup.account() == currentAccount
                ? ServiceRowCell.Factory.asLink(ITEM_BACKUP, R.drawable.orbit_cloud_24, getString(R.string.OEOrbitDataBackup), describeBackup(), size)
                : ServiceRowCell.Factory.asValue(ITEM_BACKUP, R.drawable.orbit_cloud_24, getString(R.string.OEOrbitDataBackup), describeBackup(), size));

        boolean mark = ClientMarkSync.isShown(user.id);
        items.add(ServiceRowCell.Factory.asLink(ITEM_MARK, R.drawable.msg_exteraless_seal, getString(R.string.OEOrbitMark),
                getString(R.string.OEOrbitDataMark), getString(mark ? R.string.NotificationsOn : R.string.NotificationsOff)));

        BadgeDTO badge = OwnBadge.lastKnown(user.id);
        if (badge != null) {
            items.add(ServiceRowCell.Factory.asLink(ITEM_BADGE, R.drawable.msg_fave, getString(R.string.OEOrbitBadge),
                    getString(R.string.OEOrbitBadgeGiven), badge.getText()));
        }

        long expires = OrbitAccounts.tokenExpiresAt(user.id);
        items.add(ServiceRowCell.Factory.asValue(ITEM_SIGN_IN, R.drawable.orbit_key_24, getString(R.string.OEOrbitDataSignIn),
                getString(R.string.OEOrbitDataSignInInfo),
                expires > System.currentTimeMillis() ? LocaleController.getInstance().getFormatterDayMonth().format(expires) : null));

        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.OEOrbitDelete)));
        items.add(UItem.asCustom(deleteView, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asShadow(null));
    }

    private CharSequence describeBackup() {
        if (Orbit.config() == null) {
            return getString(R.string.OEOrbitUnreachable);
        }
        if (!CloudBackup.isAvailable()) {
            return getString(R.string.OEOrbitBackupOff);
        }
        if (backup == null) {
            return getString(R.string.OEOrbitChecking);
        }
        switch (backup.status) {
            case EMPTY:
                return getString(R.string.OEOrbitEmpty);
            case FAILED:
                return getString(R.string.OEOrbitUnreachable);
            default:
                return OrbitActivity.describeCopy(backup.updatedAt, null);
        }
    }

    @Override
    protected void onItemClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ITEM_BACKUP) {
            presentFragment(new OrbitBackupActivity());
        } else if (item.id == ITEM_MARK || item.id == ITEM_BADGE) {
            presentFragment(new OrbitMarkActivity());
        }
    }

    private void askAndDelete() {
        if (getParentActivity() == null || !isConnected()) {
            return;
        }
        showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(getString(R.string.OEOrbitErase))
                .setMessage(LocaleController.formatString(R.string.OEOrbitEraseConfirm, UserObject.getUserName(getUserConfig().getCurrentUser())))
                .setPositiveButton(getString(R.string.Delete), (dialog, which) -> delete())
                .setNegativeButton(getString(R.string.Cancel), null)
                .makeRed(AlertDialog.BUTTON_POSITIVE)
                .create());
    }

    private void delete() {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog progress = new AlertDialog(getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER);
        progress.setCanCancel(false);
        progress.show();
        deleting = true;
        CloudBackup.eraseAccountData(currentAccount, success -> {
            deleting = false;
            progress.dismiss();
            if (success) {
                close();
                // Only the Orbit page can show it, once this screen is gone
                AndroidUtilities.runOnUIThread(() -> BulletinFactory.global()
                        .createSimpleBulletin(R.raw.done, getString(R.string.OEOrbitErased)).show(), 400);
            } else if (BulletinFactory.canShowBulletin(this)) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.OEOrbitEraseFailed), getString(R.string.OECloudUnavailable)).show();
            }
        });
    }

    /** There is nothing left to show about an account that isn't connected. */
    private void closeDisconnected() {
        if (deleting || isFinishing() || getParentLayout() == null) {
            return;
        }
        if (!isLastFragment()) {
            removeSelfFromStack();
        } else if (!isPaused()) {
            close();
        }
    }

    /** Back to the Orbit page, which offers to connect again. */
    private void close() {
        if (isFinishing() || getParentLayout() == null) {
            return;
        }
        if (standalone) {
            presentFragment(new OrbitActivity(), true);
        } else {
            finishFragment();
        }
    }
}
