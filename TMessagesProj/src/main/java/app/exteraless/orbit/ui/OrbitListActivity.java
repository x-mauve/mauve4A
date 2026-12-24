package app.exteraless.orbit.ui;

import android.os.Bundle;

import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;

import app.exteraless.backup.CloudBackup;
import app.exteraless.orbit.OrbitConnections;
import app.exteraless.services.ui.ServiceListActivity;

/** A screen of Orbit that follows its state. */
abstract class OrbitListActivity extends ServiceListActivity implements NotificationCenter.NotificationCenterDelegate {

    protected OrbitListActivity() {
        this(null);
    }

    protected OrbitListActivity(Bundle args) {
        super(args);
    }

    protected final boolean isConnected() {
        return OrbitConnections.get().isConnected(getUserConfig().getClientUserId());
    }

    /** User id of the account that holds the backup, 0 for none. */
    static long backupUserId() {
        int account = CloudBackup.account();
        return account >= 0 ? UserConfig.getInstance(account).getClientUserId() : 0;
    }

    @Override
    public boolean onFragmentCreate() {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.orbitStateDidChange);
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.orbitConfigDidLoad);
        getNotificationCenter().addObserver(this, NotificationCenter.mainUserInfoChanged);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.orbitStateDidChange);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.orbitConfigDidLoad);
        getNotificationCenter().removeObserver(this, NotificationCenter.mainUserInfoChanged);
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        update();
    }
}
