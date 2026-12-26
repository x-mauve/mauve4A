package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.FlickerLoadingView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import app.exteraless.aether.AetherAccounts;
import app.exteraless.aether.AetherConnector;
import app.exteraless.aether.AetherDevice;
import app.exteraless.aether.AetherFailure;
import app.exteraless.aether.AetherFeed;
import app.exteraless.aether.AetherFormat;
import app.exteraless.aether.AetherLimits;
import app.exteraless.aether.AetherOverview;
import app.exteraless.aether.AetherState;
import app.exteraless.aether.AetherSyncStatus;
import app.exteraless.aether.ui.AetherPageContent.Action;
import app.exteraless.services.ui.ServiceButtonsCell;
import app.exteraless.services.ui.ServiceListActivity;
import app.exteraless.services.ui.ServiceRowCell;
import app.exteraless.updater.SupportedVersions;

/** The Aether page: a bottom tab with {@code hasMainTabs} in the arguments, a pushed screen without it. */
public class AetherActivity extends ServiceListActivity implements NotificationCenter.NotificationCenterDelegate {

    private static final int ITEM_PITCH = 1;
    private static final int ITEM_DISCONNECT = 10;
    private static final int ITEM_DEVICES_FAILED = 11;
    private static final int ITEM_ALL_LIMITS = 12;
    private static final int ITEM_TOP_UP = 13;
    private static final int ITEM_FRIENDS = 14;
    private static final int ITEM_SETTINGS = 15;
    private static final int ITEM_DELETED = 16;
    private static final int ITEM_DEVICES_LOADING = 20;
    /** The lower bits are of the device ID. */
    private static final int ITEM_DEVICE = 1 << 30;

    /** What the server allows as long as it hasn't said otherwise. */
    private static final int DEVICE_LIMIT = 5;
    private static final int LOADING_ROWS = 3;

    private static final int CROSSFADE = 200;
    private static final int MINUTE = 60_000;

    private AetherHeaderView headerView;
    private AetherNumbersView numbersView;
    private AetherSyncCell syncView;
    private ServiceButtonsCell storeView;
    private FrameLayout oldDeletionsView;
    private AetherActionsView connectView;
    private TextView revokeNoteView;
    private AetherStateView stateView;
    private ImageView fadingView;

    /** Whose state the page shows. */
    private long userId;
    private AetherState state;
    private AetherFailure failure;
    /** The last numbers of a connected account, null until there are some. */
    private AetherOverview overview;
    /** There are no numbers, and asking for them didn't work. */
    private boolean overviewFailed;
    /** Deleted messages on this phone, null until they are counted. */
    private Integer deletedCount;
    /** The last sync that the page knows of. */
    private long syncedAt;
    /** The account whose sync the page listens to, -1 for none. */
    private int observedAccount = -1;
    /** The page says how long ago the last sync was. */
    private final Runnable minuteRunnable = this::onMinute;
    /** The other phones of the account, for {@link AetherState#DEVICE_LIMIT}. Null until they come. */
    private List<AetherDevice> devices;
    private boolean devicesFailed;
    /** Whose list is on its way, 0 for nobody's. */
    private long devicesAskedFor;
    /** How many phones the account may have. */
    private int deviceLimit = DEVICE_LIMIT;
    /** IDs of the devices that are being revoked. */
    private final Set<String> revoking = new HashSet<>();

    public AetherActivity() {
        this(null);
    }

    public AetherActivity(Bundle args) {
        super(args);
    }

    /** Opens a part of Aether by its name in links; what needs a connection falls back to this page. */
    public static BaseFragment forLink(String screen) {
        if ("aether_deleted".equals(screen)) {
            return new AetherDeletedActivity();
        }
        if ("aether_removed".equals(screen)) {
            return new AetherRemovedActivity();
        }
        if ("aether_settings".equals(screen)
                && AetherAccounts.get().state(UserConfig.getInstance(account()).getClientUserId()) == AetherState.CONNECTED) {
            return new AetherSettingsActivity();
        }
        return new AetherActivity();
    }

    @Override
    public boolean onFragmentCreate() {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.aetherStateDidChange);
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.activeAccountChanged);
        observeSync(account());
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.aetherStateDidChange);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.activeAccountChanged);
        observeSync(-1);
        super.onFragmentDestroy();
    }

    private void observeSync(int account) {
        if (observedAccount == account) {
            return;
        }
        if (observedAccount >= 0) {
            NotificationCenter.getInstance(observedAccount).removeObserver(this, NotificationCenter.aetherSyncDidChange);
        }
        observedAccount = account;
        if (account >= 0) {
            NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.aetherSyncDidChange);
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.aetherSyncDidChange) {
            onSyncChanged();
            return;
        }
        if (id == NotificationCenter.activeAccountChanged) {
            observeSync(account());
        }
        updateState(!isPaused);
        if (!isPaused && (id == NotificationCenter.activeAccountChanged || needsDevices() || needsOverview())) {
            refresh();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        updateState(false);
        refresh();
        loadCount();
        AndroidUtilities.cancelRunOnUIThread(minuteRunnable);
        AndroidUtilities.runOnUIThread(minuteRunnable, MINUTE);
    }

    @Override
    public void onPause() {
        super.onPause();
        AndroidUtilities.cancelRunOnUIThread(minuteRunnable);
    }

    private void onMinute() {
        bindSync(true);
        AndroidUtilities.runOnUIThread(minuteRunnable, MINUTE);
    }

    private void onSyncChanged() {
        if (listView == null || state != AetherState.CONNECTED) {
            return;
        }
        AetherSyncStatus status = bindSync(!isPaused);
        if (status.lastSuccessAt != syncedAt) {
            // Aether answers, so the numbers may come too, and there are more messages to count
            syncedAt = status.lastSuccessAt;
            loadCount();
            if (!isPaused) {
                loadOverview();
            }
        }
    }

    private AetherSyncStatus bindSync(boolean animated) {
        AetherSyncStatus status = AetherFeed.status(account());
        if (syncView != null && status.kind != AetherSyncStatus.Kind.STOPPED) {
            syncView.bind(status, AetherFeed.now(), animated);
        }
        return status;
    }

    /** The person wants everything on the page to be fresh. */
    private void sync() {
        AetherFeed.sync(account());
        loadOverview();
    }

    private void loadCount() {
        long asked = userId;
        AetherFeed.loadCount(account(), count -> {
            if (userId == asked && !count.equals(deletedCount)) {
                deletedCount = count;
                if (listView != null && state == AetherState.CONNECTED) {
                    numbersView.bind(overview, deletedCount, false);
                }
            }
        });
    }

    /** The person may come back from the bot or from another phone, where something has changed. */
    private void refresh() {
        if (state == AetherState.DEVICE_LIMIT) {
            loadDevices();
        } else {
            AetherConnector.refresh(account());
            loadOverview();
        }
    }

    private boolean needsOverview() {
        return state == AetherState.CONNECTED && overview == null && !overviewFailed;
    }

    private void loadOverview() {
        long asked = userId;
        AetherConnector.loadOverview(account(), () -> {
            if (userId != asked || state != AetherState.CONNECTED || listView == null) {
                return;
            }
            // Old numbers are better than none, and without them the page has to say why
            overview = AetherConnector.overview(account());
            overviewFailed = overview == null;
            bindOverview(true);
            update();
        });
    }

    private boolean needsDevices() {
        return state == AetherState.DEVICE_LIMIT && devices == null && !devicesFailed;
    }

    /** Not the one of the fragment: the page may outlive a switch to another account. */
    private static int account() {
        return UserConfig.selectedAccount;
    }

    // The name stands under the logo
    @Override
    protected CharSequence title() {
        return null;
    }

    @Override
    protected boolean hasHeader() {
        return false;
    }

    @Override
    protected void createViews(Context context) {
        Theme.ResourcesProvider resourcesProvider = getResourceProvider();
        headerView = new AetherHeaderView(context, resourcesProvider);
        oldDeletionsView = new FrameLayout(context);
        oldDeletionsView.addView(new AetherTintedView(context, resourcesProvider, R.drawable.aether_info_24, getString(R.string.OEAetherOldDeletions)),
                LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 12, 12, 12, 0));
        numbersView = new AetherNumbersView(context, resourcesProvider);
        syncView = new AetherSyncCell(context, resourcesProvider, this::sync);
        storeView = new ServiceButtonsCell(context, resourcesProvider);
        connectView = new AetherActionsView(context, resourcesProvider, 12, this::onAction);
        revokeNoteView = AetherNote.create(context, resourcesProvider);
        revokeNoteView.setPadding(dp(24), dp(10), dp(24), 0);
        revokeNoteView.setText(getString(R.string.OEAetherRevokeNote));
        stateView = new AetherStateView(context, resourcesProvider, this::onAction);
        fadingView = null;
        readState();
        bindState();
    }

    @Override
    protected void onViewCreated(View view) {
        super.onViewCreated(view);
        // The glass has just switched the list to sections that don't know the Segments divider style
        listView.setLegacySections(true);
    }

    private void readState() {
        userId = UserConfig.getInstance(account()).getClientUserId();
        state = AetherAccounts.get().state(userId);
        failure = AetherAccounts.get().failure(userId);
        overview = state == AetherState.CONNECTED ? AetherConnector.overview(account()) : null;
        if (overview != null) {
            overviewFailed = false;
        }
    }

    private void updateState(boolean animated) {
        if (listView == null) {
            return;
        }
        long oldUserId = userId;
        AetherState oldState = state;
        AetherFailure oldFailure = failure;
        readState();
        if (userId == oldUserId && state == oldState && failure == oldFailure) {
            bindOverview(animated);
            bindSync(animated);
            listView.adapter.update(animated);
            return;
        }
        if (animated) {
            fadeOut();
        }
        devices = null;
        devicesFailed = false;
        overviewFailed = false;
        if (userId != oldUserId) {
            deletedCount = null;
            loadCount();
        }
        deviceLimit = DEVICE_LIMIT;
        revoking.clear();
        bindState();
        listView.adapter.update(false);
        listView.scrollToPosition(0);
    }

    private void bindState() {
        AetherPageContent content = AetherPageContent.of(state, failure);
        switch (state) {
            case NOT_CONNECTED:
                bindOverview(false);
                headerView.setTexts(getString(content.title), getString(content.text));
                headerView.setBadge(0, false);
                connectView.bind(content);
                break;
            case DEVICE_LIMIT:
                bindOverview(false);
                headerView.setTexts(AetherDevicesText.title(deviceLimit), getString(R.string.OEAetherDevicesText));
                headerView.setBadge(R.drawable.aether_phone_24, false);
                break;
            case CONNECTED:
                headerView.setBadge(0, false);
                bindOverview(false);
                syncedAt = bindSync(false).lastSuccessAt;
                break;
            default:
                stateView.bind(content);
                break;
        }
    }

    private void bindOverview(boolean animated) {
        headerView.setDistances(40, 18, state == AetherState.CONNECTED && !overviewFailed ? 0 : 28);
        if (state != AetherState.CONNECTED) {
            return;
        }
        headerView.setTexts(getString(R.string.OEAether), overview != null ? AetherText.memberSince(overview.memberSince) : null);
        if (overview == null && !overviewFailed) {
            headerView.setTextLoading();
        }
        numbersView.bind(overview, deletedCount, animated);
        if (overview != null) {
            String store = overview.links.store;
            String invite = overview.links.invite;
            storeView.setPrimary(store != null ? getString(R.string.OEAetherStore) : null, 0, () -> openLink(store));
            storeView.setSecondary(invite != null ? getString(R.string.OEAetherInvite) : null, 0, () -> openLink(invite));
        }
    }

    private void openLink(String link) {
        AetherConnector.openLink(this, account(), link);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        switch (state) {
            case NOT_CONNECTED:
                addView(items, headerView);
                items.add(pitch(0, R.drawable.aether_deleted_24, R.string.OEAetherPitchDeleted, R.string.OEAetherPitchDeletedInfo));
                items.add(pitch(1, R.drawable.aether_sync_24, R.string.OEAetherPitchMissed, R.string.OEAetherPitchMissedInfo));
                items.add(pitch(2, R.drawable.aether_history_24, R.string.OEAetherPitchHistory, R.string.OEAetherPitchHistoryInfo));
                addView(items, oldDeletionsView);
                addView(items, connectView);
                break;
            case DEVICE_LIMIT:
                addView(items, headerView);
                addDevices(items);
                addView(items, revokeNoteView);
                break;
            case CONNECTED:
                addView(items, headerView);
                addOverview(items);
                items.add(ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asLink(ITEM_SETTINGS, R.drawable.aether_settings_24,
                        getString(R.string.OEAetherSettings), getString(R.string.OEAetherSettingsInfo), null)));
                items.add(ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asLink(ITEM_DELETED, R.drawable.aether_deleted_24,
                        getString(R.string.OEAetherDeletedMessages), getString(R.string.OEAetherDeletedMessagesInfo), null)));
                items.add(UItem.asShadow(null));
                items.add(ServiceRowCell.Factory.asDanger(ITEM_DISCONNECT, R.drawable.aether_unlink_24,
                        getString(R.string.OEAetherDisconnect), null));
                break;
            default:
                addView(items, stateView);
                break;
        }
    }

    private void addOverview(ArrayList<UItem> items) {
        if (!overviewFailed) {
            addView(items, numbersView);
        }
        items.add(UItem.asCustom(syncView, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asShadow(null));
        if (overview == null) {
            return;
        }
        int limits = AetherLimits.count(overview);
        if (limits > 0) {
            items.add(UItem.asHeader(getString(R.string.OEAetherLimits)));
            addLimit(items, AetherLimits.VAULT_ENTRIES, R.string.OEAetherLimitVault);
            addLimit(items, AetherLimits.CHATS, R.string.OEAetherChats);
            addLimit(items, AetherLimits.SEARCHES, R.string.OEAetherSearchesToday);
            items.add(ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asLink(ITEM_ALL_LIMITS, 0,
                    getString(R.string.OEAetherAllLimits), null, AetherText.number(limits))));
            items.add(UItem.asShadow(null));
        }
        items.add(UItem.asHeader(getString(R.string.OEAetherReferrals)));
        if (overview.links.topup != null) {
            items.add(ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asLink(ITEM_TOP_UP, 0, getString(R.string.OEAetherTopUp), null, null)));
        }
        items.add(ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asValue(ITEM_FRIENDS, 0, getString(R.string.OEAetherFriends),
                formatString(R.string.OEAetherFriendsInfo, AetherText.number(overview.referral.percent), AetherFormat.money(overview.referral.earnedCents)),
                AetherText.number(overview.referral.invited))));
        if (overview.links.store != null || overview.links.invite != null) {
            items.add(UItem.asCustom(storeView, LayoutHelper.WRAP_CONTENT));
        }
        items.add(UItem.asShadow(null));
    }

    private void addLimit(ArrayList<UItem> items, String key, int title) {
        AetherLimits.Row row = AetherLimits.row(overview, key);
        if (row != null) {
            items.add(AetherLimitCell.Factory.of(getString(title), row));
        }
    }

    private void addDevices(ArrayList<UItem> items) {
        if (devices != null) {
            for (AetherDevice device : devices) {
                UItem row = ServiceRowCell.Factory.asButton(itemId(device), R.drawable.aether_phone_24, device.name,
                        AetherDevicesText.describe(device), getString(R.string.OEAetherRevoke), true);
                items.add(revoking.contains(device.id) ? ServiceRowCell.Factory.loading(row) : row);
            }
        } else if (devicesFailed) {
            items.add(ServiceRowCell.Factory.asButton(ITEM_DEVICES_FAILED, R.drawable.aether_warning_24,
                    getString(R.string.OEAetherNoAnswer), null, getString(R.string.OEAetherTryAgain), false));
        } else {
            for (int i = 0; i < LOADING_ROWS; i++) {
                items.add(UItem.asFlicker(ITEM_DEVICES_LOADING + i, FlickerLoadingView.USERS2_TYPE));
            }
        }
    }

    /** Stays with the device when another one goes. */
    private static int itemId(AetherDevice device) {
        return ITEM_DEVICE | device.id.hashCode() & ITEM_DEVICE - 1;
    }

    /** Outside of the sections, on the background of the page. */
    private static void addView(ArrayList<UItem> items, View view) {
        items.add(UItem.asCustomShadow(view, LayoutHelper.WRAP_CONTENT));
    }

    /** A row that only tells something. */
    private static UItem pitch(int index, int icon, int title, int text) {
        return ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asValue(ITEM_PITCH + index, icon, getString(title), getString(text), null));
    }

    @Override
    protected void onItemClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ITEM_DISCONNECT) {
            askAndDisconnect();
        } else if (item.id == ITEM_DEVICES_FAILED) {
            loadDevices();
        } else if (item.id == ITEM_DELETED) {
            presentFragment(new AetherDeletedActivity());
        } else if (item.id == ITEM_ALL_LIMITS) {
            presentFragment(new AetherLimitsActivity());
        } else if (item.id == ITEM_SETTINGS) {
            presentFragment(new AetherSettingsActivity());
        } else if (item.id == ITEM_TOP_UP && overview != null) {
            openLink(overview.links.topup);
        } else if (item.id >= ITEM_DEVICE && ((ServiceRowCell) view).isOnButton(x)) {
            for (AetherDevice device : devices) {
                if (itemId(device) == item.id) {
                    revoke(device);
                    return;
                }
            }
        }
    }

    private void onAction(Action action) {
        switch (action) {
            case CONNECT:
                AetherConnector.connect(account());
                break;
            case OPEN_BOT:
                AetherConnector.openBot(this, account());
                break;
            case GET_UPDATE:
                SupportedVersions.openRelease(getContext());
                break;
        }
    }

    private void askAndDisconnect() {
        if (getParentActivity() == null) {
            return;
        }
        long asked = userId;
        AlertDialog dialog = new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(getString(R.string.OEAetherDisconnectTitle))
                .setMessage(getString(R.string.OEAetherDisconnectText))
                .setPositiveButton(getString(R.string.OEAetherDisconnectButton), (d, which) -> {
                    if (userId == asked) {
                        AetherConnector.disconnect(account());
                    }
                })
                .setNegativeButton(getString(R.string.Cancel), null)
                .create();
        showDialog(dialog);
        // The buttons are there only now
        dialog.makeRed(AlertDialog.BUTTON_POSITIVE);
    }

    private void loadDevices() {
        long asked = userId;
        if (devicesAskedFor == asked) {
            return;
        }
        devicesAskedFor = asked;
        devicesFailed = false;
        update();
        AetherConnector.devices(account(), answer -> {
            if (devicesAskedFor == asked) {
                devicesAskedFor = 0;
            }
            if (userId != asked || state != AetherState.DEVICE_LIMIT || listView == null) {
                return;
            }
            if (answer == null) {
                // A list that is already there is better than none
                devicesFailed = true;
            } else {
                devices = new ArrayList<>();
                for (AetherDevice device : answer.list) {
                    if (!device.current) {
                        devices.add(device);
                    }
                }
                deviceLimit = Math.max(answer.limit, devices.size());
                if (devices.size() < answer.limit) {
                    // Revoked in the bot or on another phone, which is as good
                    AetherConnector.connect(account());
                }
            }
            bindState();
            update();
        });
    }

    private void revoke(AetherDevice device) {
        if (!revoking.add(device.id)) {
            return;
        }
        update();
        long asked = userId;
        AetherConnector.revoke(account(), device.id, success -> {
            if (userId != asked || state != AetherState.DEVICE_LIMIT || devices == null) {
                return;
            }
            revoking.remove(device.id);
            if (success) {
                devices.remove(device);
            } else if (BulletinFactory.canShowBulletin(this)) {
                BulletinFactory.of(this).createErrorBulletin(getString(R.string.OEAetherFailedUnreachable)).show();
            }
            update();
        });
    }

    /** Leaves a picture of the page over it for a moment. What the old and the new state share seems to stay in place. */
    private void fadeOut() {
        removeFadingView();
        if (!listView.isAttachedToWindow() || listView.getWidth() <= 0 || listView.getHeight() <= 0) {
            return;
        }
        FrameLayout contentView = (FrameLayout) fragmentView;
        Bitmap picture;
        try {
            picture = Bitmap.createBitmap(contentView.getWidth(), contentView.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(picture);
            canvas.drawColor(Theme.getColor(Theme.key_windowBackgroundGray, getResourceProvider()));
            canvas.translate(listView.getX(), listView.getY());
            listView.draw(canvas);
        } catch (Throwable e) {
            // Without memory for the picture the state just changes
            FileLog.e(e);
            return;
        }
        ImageView view = fadingView = new ImageView(getContext());
        view.setImageBitmap(picture);
        // Under the header with the back button
        contentView.addView(view, contentView.indexOfChild(listView) + 1, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        view.animate().alpha(0f).setDuration(CROSSFADE).setListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                AndroidUtilities.removeFromParent(view);
                if (fadingView == view) {
                    fadingView = null;
                }
            }
        });
    }

    private void removeFadingView() {
        if (fadingView != null) {
            // An animation that is canceled before its first frame never tells its listener
            fadingView.animate().setListener(null).cancel();
            AndroidUtilities.removeFromParent(fadingView);
            fadingView = null;
        }
    }
}
