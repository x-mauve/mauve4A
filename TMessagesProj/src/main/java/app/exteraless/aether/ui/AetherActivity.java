package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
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
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import app.exteraless.aether.AetherAccounts;
import app.exteraless.aether.AetherDevice;
import app.exteraless.aether.AetherFailure;
import app.exteraless.aether.AetherState;
import app.exteraless.aether.ui.AetherPageContent.Action;
import app.exteraless.services.ui.ServiceListActivity;
import app.exteraless.services.ui.ServiceRowCell;
import app.exteraless.updater.SupportedVersions;

/** The Aether page: a bottom tab with {@code hasMainTabs} in the arguments, a pushed screen without it. */
public class AetherActivity extends ServiceListActivity implements NotificationCenter.NotificationCenterDelegate {

    private static final int ITEM_PITCH = 1;
    private static final int ITEM_DISCONNECT = 10;
    private static final int ITEM_DEVICE = 100;

    private static final int CROSSFADE = 200;

    private AetherHeaderView headerView;
    private FrameLayout oldDeletionsView;
    private AetherActionsView connectView;
    private TextView revokeNoteView;
    private AetherStateView stateView;
    private ImageView fadingView;

    private AetherState state;
    private AetherFailure failure;
    /** The other phones of the account, for {@link AetherState#DEVICE_LIMIT}. */
    private List<AetherDevice> devices = Collections.emptyList();
    /** How many phones an account may have. */
    private int deviceLimit = 5;

    public AetherActivity() {
        this(null);
    }

    public AetherActivity(Bundle args) {
        super(args);
    }

    @Override
    public boolean onFragmentCreate() {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.aetherStateDidChange);
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.activeAccountChanged);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.aetherStateDidChange);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.activeAccountChanged);
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        updateState(!isPaused);
    }

    @Override
    public void onResume() {
        super.onResume();
        updateState(false);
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
        headerView.setDistances(40, 18, 28);
        oldDeletionsView = new FrameLayout(context);
        oldDeletionsView.addView(new AetherTintedView(context, resourcesProvider, R.drawable.aether_info_24, getString(R.string.OEAetherOldDeletions)),
                LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 12, 12, 12, 0));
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
        // The page may outlive a switch to another account, unlike the account it was opened with
        long userId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        state = AetherAccounts.get().state(userId);
        failure = AetherAccounts.get().failure(userId);
    }

    private void updateState(boolean animated) {
        if (listView == null) {
            return;
        }
        AetherState oldState = state;
        AetherFailure oldFailure = failure;
        readState();
        if (state == oldState && failure == oldFailure) {
            listView.adapter.update(animated);
            return;
        }
        if (animated) {
            fadeOut();
        }
        bindState();
        listView.adapter.update(false);
        listView.scrollToPosition(0);
    }

    private void bindState() {
        AetherPageContent content = AetherPageContent.of(state, failure);
        switch (state) {
            case NOT_CONNECTED:
                headerView.setTexts(getString(content.title), getString(content.text));
                headerView.setBadge(0, false);
                connectView.bind(content);
                break;
            case DEVICE_LIMIT:
                headerView.setTexts(AetherDevicesText.title(deviceLimit), getString(R.string.OEAetherDevicesText));
                headerView.setBadge(R.drawable.aether_phone_24, false);
                break;
            case CONNECTED:
                headerView.setTexts(getString(R.string.OEAether), null);
                headerView.setBadge(0, false);
                break;
            default:
                stateView.bind(content);
                break;
        }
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
                for (int i = 0; i < devices.size(); i++) {
                    AetherDevice device = devices.get(i);
                    items.add(ServiceRowCell.Factory.asButton(ITEM_DEVICE + i, R.drawable.aether_phone_24, device.name,
                            AetherDevicesText.describe(device), getString(R.string.OEAetherRevoke), true));
                }
                addView(items, revokeNoteView);
                break;
            case CONNECTED:
                addView(items, headerView);
                items.add(ServiceRowCell.Factory.asDanger(ITEM_DISCONNECT, R.drawable.aether_unlink_24,
                        getString(R.string.OEAetherDisconnect), null));
                break;
            default:
                addView(items, stateView);
                break;
        }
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
        int device = item.id - ITEM_DEVICE;
        if (device >= 0 && device < devices.size() && ((ServiceRowCell) view).isOnButton(x)) {
            revoke(devices.get(device).id);
        }
    }

    private void onAction(Action action) {
        if (action == Action.GET_UPDATE) {
            SupportedVersions.openRelease(getContext());
        }
    }

    private void revoke(String deviceId) {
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
