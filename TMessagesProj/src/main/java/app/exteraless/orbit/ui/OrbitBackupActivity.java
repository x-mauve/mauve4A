package app.exteraless.orbit.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;

import app.exteraless.backup.BackupActions;
import app.exteraless.backup.CloudBackup;
import app.exteraless.orbit.Orbit;
import app.exteraless.orbit.OrbitBackup;
import app.exteraless.services.ui.ServiceRowCell;

/** What is known about the copy of the settings in Orbit, and what never gets into it. */
public class OrbitBackupActivity extends OrbitListActivity {

    private static final int ITEM_ACCOUNT = 1;
    private static final int ITEM_DEVICE = 2;
    private static final int ITEM_VERSION = 3;
    private static final int ITEM_SIZE = 4;
    private static final int ITEM_DELETE = 5;
    private static final int ITEM_STAYS = 10;

    private static final int[] STAYS_HERE = {
            R.string.OEOrbitStaysKeys, R.string.OEOrbitStaysNames, R.string.OEOrbitStaysBookmarks,
            R.string.OEOrbitStaysExceptions, R.string.OEOrbitStaysWeather
    };

    private OrbitBackupHeaderView headerView;

    private final BackupActions backupActions = new BackupActions(this, new BackupActions.Listener() {
        @Override
        public void onStateChanged(BackupActions.State state) {
            idle = state == BackupActions.State.IDLE;
            update();
        }

        @Override
        public void onResult(OrbitBackup.Result result) {
            setCloud(result);
        }
    });
    private boolean idle = true;

    /** The last answer about the copy, null while waiting for the first one. */
    private OrbitBackup.Result cloud;
    /** The account that answer is about. */
    private long cloudUserId;
    private int checks;

    @Override
    public boolean onFragmentCreate() {
        checkCloud();
        return super.onFragmentCreate();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        checkCloud();
        update();
    }

    private void checkCloud() {
        long userId = backupUserId();
        if (userId != cloudUserId) {
            cloudUserId = userId;
            cloud = null;
        }
        int check = ++checks;
        CloudBackup.check(result -> {
            if (check == checks) {
                setCloud(result != null ? result : OrbitBackup.Result.UNKNOWN);
            }
        });
    }

    private void setCloud(OrbitBackup.Result result) {
        // Answers that are still on their way know less than this one
        checks++;
        cloud = result;
        update();
    }

    @Override
    protected CharSequence title() {
        return getString(R.string.OEOrbitBackupTitle);
    }

    @Override
    protected void createViews(Context context) {
        headerView = new OrbitBackupHeaderView(context, getResourceProvider());
        updateHeader();
    }

    @Override
    protected void update() {
        if (headerView != null) {
            updateHeader();
        }
        super.update();
    }

    private void updateHeader() {
        int account = CloudBackup.account();
        int title;
        CharSequence text = "";
        // There is nothing to choose here, so a copy from another device is just a copy
        switch (OrbitPageState.select(Orbit.isBelowMinimumVersion(), account >= 0, Orbit.config() != null,
                CloudBackup.isAvailable(), cloud != null ? cloud.status : null, cloud != null && cloud.own, false)) {
            case OUTDATED:
                title = R.string.OEOrbitOutdated;
                text = OrbitActivity.outdatedText();
                break;
            case FIRST_LAUNCH:
                title = R.string.OEOrbitNotConnected;
                break;
            case NO_CONNECTION:
                title = R.string.OEOrbitUnreachable;
                text = OrbitActivity.unreachableText();
                break;
            case BACKUP_OFF:
                title = R.string.OEOrbitBackupOff;
                text = getString(R.string.OEOrbitBackupOffText);
                break;
            case CHECKING:
                title = R.string.OEOrbitChecking;
                break;
            case NEWER_FORMAT:
                title = R.string.OEOrbitNewer;
                text = getString(R.string.OEOrbitNewerText);
                break;
            case EMPTY:
                title = R.string.OEOrbitEmpty;
                text = getString(R.string.OEOrbitEmptyText);
                break;
            default:
                title = R.string.OEOrbitSaved;
                text = OrbitActivity.describeCopy(cloud.updatedAt, null);
                break;
        }
        headerView.set(account >= 0 ? UserConfig.getInstance(account).getCurrentUser() : null, getString(title), text);
    }

    private boolean hasCopy() {
        return cloud != null && cloud.status == OrbitBackup.Status.OK;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asCustomShadow(headerView, LayoutHelper.WRAP_CONTENT));

        int account = CloudBackup.account();
        if (account >= 0) {
            items.add(UItem.asHeader(getString(R.string.OEOrbitThisBackup)));
            String name = UserObject.getUserName(UserConfig.getInstance(account).getCurrentUser());
            items.add(CloudBackup.isAvailable() && CloudBackup.accounts().size() > 1
                    ? ServiceRowCell.Factory.asLink(ITEM_ACCOUNT, 0, getString(R.string.OECloudAccount), null, name)
                    : ServiceRowCell.Factory.asValue(ITEM_ACCOUNT, 0, getString(R.string.OECloudAccount), null, name));
            if (cloud != null) {
                addValue(items, ITEM_DEVICE, R.string.OEOrbitDevice, hasCopy() ? OrbitActivity.deviceOf(cloud) : null);
                addValue(items, ITEM_VERSION, R.string.OEOrbitVersion, cloud.versionName);
                addValue(items, ITEM_SIZE, R.string.OEOrbitSize, describeSize(cloud.dataBytes));
            }
            items.add(UItem.asShadow(null));
        }

        items.add(UItem.asHeader(getString(R.string.OEOrbitStaysHere)));
        for (int i = 0; i < STAYS_HERE.length; i++) {
            items.add(ServiceRowCell.Factory.asValue(ITEM_STAYS + i, 0, getString(STAYS_HERE[i]), null, null));
        }
        items.add(UItem.asShadow(getString(R.string.OEOrbitNotEncrypted)));

        if (hasCopy()) {
            items.add(UItem.asButton(ITEM_DELETE, R.drawable.msg_delete, getString(R.string.OEOrbitDeleteBackup)).red().setEnabled(idle));
            items.add(UItem.asShadow(null));
        }
    }

    private static void addValue(ArrayList<UItem> items, int id, int title, String value) {
        if (!TextUtils.isEmpty(value)) {
            items.add(ServiceRowCell.Factory.asValue(id, 0, getString(title), null, value));
        }
    }

    private static String describeSize(long bytes) {
        if (bytes <= 0) {
            return null;
        }
        String size = AndroidUtilities.formatFileSize(bytes, true, false);
        long max = Orbit.maxBackupBytes();
        return max > 0 ? LocaleController.formatString(R.string.OEOrbitSizeOf, size, AndroidUtilities.formatFileSize(max, true, false)) : size;
    }

    @Override
    protected void onItemClick(UItem item, View view, int position, float x, float y) {
        if (!idle) {
            return;
        }
        if (item.id == ITEM_ACCOUNT) {
            backupActions.chooseAccount();
        } else if (item.id == ITEM_DELETE) {
            backupActions.askAndDelete();
        }
    }
}
