package app.exteraless.aether.ui;

import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;

import app.exteraless.aether.AetherAccounts;
import app.exteraless.aether.AetherState;
import app.exteraless.services.ui.ServiceListActivity;

/** A screen above the Aether page that has nothing to show once the account isn't connected. */
abstract class AetherAccountScreen extends ServiceListActivity implements NotificationCenter.NotificationCenterDelegate {

    @Override
    public boolean onFragmentCreate() {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.aetherStateDidChange);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.aetherStateDidChange);
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        closeDisconnected();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!isConnected()) {
            // The connection ended while the app was in the background
            AndroidUtilities.runOnUIThread(this::closeDisconnected);
        }
    }

    @Override
    protected void onViewCreated(View view) {
        super.onViewCreated(view);
        // As on the Aether page: the Segments divider style needs it
        listView.setLegacySections(true);
    }

    protected final boolean isConnected() {
        return AetherAccounts.get().state(getUserConfig().getClientUserId()) == AetherState.CONNECTED;
    }

    private void closeDisconnected() {
        if (isConnected() || isFinishing() || getParentLayout() == null) {
            return;
        }
        if (!isLastFragment()) {
            removeSelfFromStack();
        } else if (!isPaused()) {
            finishFragment();
        }
    }
}
