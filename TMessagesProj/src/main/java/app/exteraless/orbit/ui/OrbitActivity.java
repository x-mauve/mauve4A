package app.exteraless.orbit.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.MainTabsActivity;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

import java.util.ArrayList;

import app.exteraless.OpenExteraConfig;
import app.exteraless.appearance.MainTabsUiHelper;
import app.exteraless.appearance.SecondTab;
import app.exteraless.backup.BackupActions;
import app.exteraless.backup.CloudBackup;
import app.exteraless.orbit.Orbit;
import app.exteraless.orbit.OrbitBackup;
import app.exteraless.orbit.OrbitConnections;
import app.exteraless.orbit.OrbitConnector;
import app.exteraless.settings.OpenExteraCloudActivity;
import app.exteraless.settings.OpenExteraSettingsActivity;

/** The Mauve Orbit page: a bottom tab with {@code hasMainTabs} in the arguments, a pushed screen without it. */
public class OrbitActivity extends BaseFragment implements MainTabsActivity.TabFragmentDelegate, NotificationCenter.NotificationCenterDelegate {

    private static final int MENU_OTHER = 0;
    private static final int MENU_REFRESH = 1;
    private static final int MENU_SHOW_CONTACTS = 2;
    private static final int MENU_PREFERENCES = 3;
    private static final int MENU_DISCONNECT = 4;

    private static final int ITEM_BACKUP = 1;

    private ActionBarMenuItem otherItem;
    private UniversalRecyclerView listView;
    private OrbitHeroView heroView;
    private FrameLayout connectView;
    private TextView connectButton;
    private TextView signInNoteView;
    private TextCell backupPitchView;
    private TextCell markPitchView;
    private TextCell badgesPitchView;

    private final BackupActions backupActions = new BackupActions(this, new BackupActions.Listener() {
        @Override
        public void onStateChanged(BackupActions.State state) {
        }

        @Override
        public void onResult(OrbitBackup.Result result) {
        }
    });
    private boolean connecting;

    private boolean hasMainTabs;
    private int tabsHeight;
    private int miniPlayerPadding;

    public OrbitActivity() {
        this(null);
    }

    public OrbitActivity(Bundle args) {
        super(args);
    }

    @Override
    public boolean onFragmentCreate() {
        hasMainTabs = arguments != null && arguments.getBoolean("hasMainTabs", false);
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
        updateState(true);
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        // The bar style may change while the page is alive, and the view is rebuilt then
        tabsHeight = hasMainTabs ? dp(MainTabsUiHelper.getTabsViewHeightDp()) : 0;

        if (!hasMainTabs) {
            simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        }
        simpleActionBar.setTitle(getString(R.string.OEOrbit));
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_REFRESH) {
                    refresh();
                } else if (id == MENU_SHOW_CONTACTS) {
                    // This page is destroyed by the change, so let the menu finish the click first
                    AndroidUtilities.runOnUIThread(() -> SecondTab.choose(SecondTab.CONTACTS));
                } else if (id == MENU_PREFERENCES) {
                    presentFragment(new OpenExteraSettingsActivity());
                } else if (id == MENU_DISCONNECT) {
                    askAndDisconnect();
                }
            }
        });

        otherItem = simpleActionBar.createMenu().addItem(MENU_OTHER, R.drawable.ic_ab_other);
        otherItem.setContentDescription(getString(R.string.AccDescrMoreOptions));
        otherItem.addSubItem(MENU_REFRESH, R.drawable.msg_retry, getString(R.string.OEOrbitRefresh));
        if (hasMainTabs) {
            otherItem.addSubItem(MENU_SHOW_CONTACTS, R.drawable.msg_contacts, getString(R.string.OEOrbitShowContacts));
        }
        otherItem.addSubItem(MENU_PREFERENCES, R.drawable.msg_settings, getString(R.string.OEOrbitPreferences));
        otherItem.addSubItem(MENU_DISCONNECT, R.drawable.msg_leave, getString(R.string.OEOrbitDisconnect))
                .setColorKeys(Theme.key_text_RedRegular, Theme.key_text_RedRegular);

        createStateViews(context);

        FrameLayout contentView = new FrameLayout(context);
        ThemeBind.backgroundColor(contentView, Theme.key_windowBackgroundGray, getResourceProvider());

        listView = new UniversalRecyclerView(this, this::fillItems, (item, view, position, x, y) -> onItemClick(item), null);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        listView.adapter.setApplyBackground(false);
        contentView.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        updateState(false);

        fragmentView = contentView;
        if (hasMainTabs) {
            // Inside the tabs nobody but the page itself listens to the insets
            ViewCompat.setOnApplyWindowInsetsListener(fragmentView, this::onInsetsInternal);
        }
        return fragmentView;
    }

    private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asCustom(heroView, LayoutHelper.WRAP_CONTENT));
        if (isConnected()) {
            if (CloudBackup.isAvailable()) {
                items.add(UItem.asShadow(null));
                items.add(UItem.asButton(ITEM_BACKUP, R.drawable.orbit_cloud_24, getString(R.string.OEOrbitBackup)));
            }
            return;
        }
        items.add(UItem.asCustom(connectView, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asCustom(signInNoteView, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.OEOrbitWhatYouGet)));
        items.add(UItem.asCustom(backupPitchView, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asCustom(markPitchView, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asCustom(badgesPitchView, LayoutHelper.WRAP_CONTENT));
    }

    private void onItemClick(UItem item) {
        if (item.id == ITEM_BACKUP) {
            presentFragment(new OpenExteraCloudActivity());
        }
    }

    private void createStateViews(Context context) {
        heroView = new OrbitHeroView(context, getResourceProvider());

        connectButton = createButton(context, getResourceProvider());
        connectButton.setOnClickListener(v -> connect());
        connectView = new FrameLayout(context);
        connectView.addView(connectButton, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.CENTER, 18, 14, 18, 14));

        signInNoteView = new TextView(context);
        signInNoteView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        signInNoteView.setPadding(dp(21), dp(14), dp(21), dp(14));
        signInNoteView.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        ThemeBind.textColor(signInNoteView, Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider());
        signInNoteView.setText(getString(R.string.OEOrbitSignInNote));

        backupPitchView = createPitch(context, R.drawable.orbit_cloud_24, R.string.OEOrbitBackup, true);
        backupPitchView.setSubtitle(getString(R.string.OEOrbitBackupPitch));
        markPitchView = createPitch(context, R.drawable.msg_exteraless_seal, R.string.OEOrbitMark, true);
        badgesPitchView = createPitch(context, R.drawable.msg_fave, R.string.OEOrbitBadges, false);
        badgesPitchView.setSubtitle(getString(R.string.OEOrbitBadgesPitch));
    }

    /** A row that only tells something, so it is a plain view the list doesn't make clickable. */
    private TextCell createPitch(Context context, int icon, int title, boolean divider) {
        TextCell cell = new TextCell(context, getResourceProvider());
        cell.heightDp = 64;
        cell.setTextAndIcon(getString(title), icon, divider);
        return cell;
    }

    static TextView createButton(Context context, Theme.ResourcesProvider resourcesProvider) {
        TextView button = new TextView(context);
        button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        button.setTypeface(AndroidUtilities.bold());
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setPadding(dp(20), 0, dp(20), 0);
        ThemeBind.textColor(button, Theme.key_featuredStickers_buttonText, resourcesProvider);
        ThemeBind.selectorBackground(button,
                Theme.AdaptiveRipple.filledRect(Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider), ExteraConfig.getPillRadius(24)),
                ThemeBind.of(Theme.key_featuredStickers_addButton), ThemeBind.adaptiveRipple(Theme.key_featuredStickers_addButton), resourcesProvider);
        return button;
    }

    private boolean isConnected() {
        return OrbitConnections.get().isConnected(getUserConfig().getClientUserId());
    }

    private void updateState(boolean animated) {
        if (listView == null) {
            return;
        }
        TLRPC.User user = getUserConfig().getCurrentUser();
        if (user == null) {
            // The account is logging out, and this page goes away with it
            return;
        }
        boolean connected = isConnected();
        heroView.setAccount(user, getString(connected ? R.string.OEOrbitConnected : R.string.OEOrbitNotConnected));
        heroView.setLook(connected ? OrbitHeroView.Look.SAVED : OrbitHeroView.Look.DETACHED);
        if (connected) {
            heroView.setTexts(getString(R.string.OEOrbitFull), getString(R.string.OEOrbitPlaceholder));
        } else {
            heroView.setTexts(getString(R.string.OEOrbitConnectTitle), getString(R.string.OEOrbitConnectText));
        }
        connectButton.setText(connecting ? getString(R.string.OEOrbitConnecting)
                : LocaleController.formatString(R.string.OEOrbitConnectAs, UserObject.getUserName(user)));
        connectButton.setEnabled(!connecting);
        connectButton.setAlpha(connecting ? 0.6f : 1f);
        markPitchView.setSubtitle(getString(OpenExteraConfig.showClientMark.Bool() ? R.string.OEOrbitMarkPitch : R.string.OEOrbitMarkOff));
        otherItem.setSubItemShown(MENU_DISCONNECT, connected && !Orbit.isBelowMinimumVersion());
        listView.adapter.update(animated);
    }

    private void connect() {
        if (connecting || getParentActivity() == null) {
            return;
        }
        if (CloudBackup.accounts().isEmpty()) {
            showDialog(new OrbitConnectSheet(this, autoSave -> connect(true, autoSave)));
        } else {
            connect(false, null);
        }
    }

    /**
     * @param firstAccount it becomes the backup account
     * @param autoSave     what the person chose, null to leave it as it is
     */
    private void connect(boolean firstAccount, @Nullable Boolean autoSave) {
        connecting = true;
        updateState(true);
        OrbitConnector.connect(currentAccount, outcome -> {
            connecting = false;
            // The choice counts even if the page is gone by now
            if (outcome == OrbitConnector.Outcome.CONNECTED && firstAccount) {
                CloudBackup.setAccount(currentAccount);
                if (autoSave != null) {
                    CloudBackup.setAutoSync(autoSave);
                }
                startBackup();
            }
            updateState(true);
            if (outcome != OrbitConnector.Outcome.CONNECTED) {
                showConnectError(outcome);
            }
        });
    }

    private void startBackup() {
        if (!CloudBackup.isAutoSync()) {
            return;
        }
        CloudBackup.check(cloud -> {
            if (cloud == null) {
                return;
            }
            // The switch may have moved while the answer was on its way
            switch (OrbitConnector.backupStep(true, CloudBackup.isAutoSync(), cloud.status, CloudBackup.isOwnCopy(cloud))) {
                case SAVE:
                    backupActions.save();
                    break;
                case ASK:
                    backupActions.askWhatToKeep(cloud);
                    break;
            }
        });
    }

    private void showConnectError(OrbitConnector.Outcome outcome) {
        if (!BulletinFactory.canShowBulletin(this)) {
            return;
        }
        int reason = outcome == OrbitConnector.Outcome.UNREACHABLE ? R.string.OECloudUnavailable
                : outcome == OrbitConnector.Outcome.OUTDATED ? R.string.OEUpdateRequiredTitle : R.string.OEOrbitLoginFailed;
        BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.OEOrbitConnectFailed), getString(reason)).show();
    }

    private void askAndDisconnect() {
        if (getParentActivity() == null) {
            return;
        }
        boolean holdsBackup = CloudBackup.account() == currentAccount;
        showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(getString(R.string.OEOrbitDisconnectTitle))
                .setMessage(LocaleController.formatString(
                        holdsBackup ? R.string.OEOrbitDisconnectText : R.string.OEOrbitDisconnectTextMark,
                        UserObject.getUserName(getUserConfig().getCurrentUser())))
                .setPositiveButton(getString(R.string.OEOrbitDisconnect), (dialog, which) -> disconnect())
                .setNegativeButton(getString(R.string.Cancel), null)
                .makeRed(AlertDialog.BUTTON_POSITIVE)
                .create());
    }

    private void disconnect() {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog progress = new AlertDialog(getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER);
        progress.setCanCancel(false);
        progress.show();
        OrbitConnector.disconnect(currentAccount, success -> {
            progress.dismiss();
            updateState(true);
            if (!success && BulletinFactory.canShowBulletin(this)) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.OEOrbitDisconnectFailed), 4).show();
            }
        });
    }

    private void refresh() {
        Orbit.refreshNow(success -> {
            if (fragmentView == null || isFinishing() || getParentActivity() == null) {
                return;
            }
            BulletinFactory.of(this).createSimpleBulletin(success ? R.raw.done : R.raw.error,
                    getString(success ? R.string.OEOrbitRefreshed : R.string.OEOrbitUnreachable)).show();
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        Bulletin.addDelegate(this, new Bulletin.Delegate() {
            @Override
            public int getTopOffset(int tag) {
                return AndroidUtilities.statusBarHeight + ActionBar.getCurrentActionBarHeight();
            }

            @Override
            public int getBottomOffset(int tag) {
                return mSystemInsets.bottom + tabsHeight + miniPlayerPadding;
            }
        });
        updateState(false);
        if (!hasMainTabs) {
            OrbitTabHint.onOpened();
        }
    }

    // As a tab the page is resumed ahead of time, before anybody sees it
    @Override
    public void onParentTabAppear() {
        OrbitTabHint.onOpened();
    }

    @Override
    public void onPause() {
        super.onPause();
        Bulletin.removeDelegate(this);
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public boolean drawEdgeNavigationBar() {
        return !hasMainTabs;
    }

    @Override
    protected void onViewCreated(View view) {
        super.onViewCreated(view);
        updateListPadding();
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        updateListPadding();
    }

    /** The base class pads the list for the header and the system bars; the tabs and the mini player come on top of that. */
    private void updateListPadding() {
        if (listView == null) {
            return;
        }
        int bottom = mSystemInsets.bottom;
        listView.setPadding(listView.getPaddingLeft(), listView.getPaddingTop(), listView.getPaddingRight(),
                bottom + BaseFragmentSimpleGlass.getOverscan(bottom) + tabsHeight + miniPlayerPadding);
    }

    @Override
    public void setMiniPlayerInset(float inset, int padding) {
        if (miniPlayerPadding != padding) {
            miniPlayerPadding = padding;
            updateListPadding();
        }
    }

    @Override
    public void onParentScrollToTop() {
        if (listView != null) {
            listView.smoothScrollToPosition(0);
        }
    }

    @Override
    public boolean canParentTabsSlide(MotionEvent ev, boolean forward) {
        return true;
    }

    @Nullable
    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public GlassSourceRenderNode getGlassSource() {
        return getBaseSimpleGlass().getGlassSource();
    }

    @Override
    public GlassSourceRenderNode getFrostedGlassSource() {
        return getBaseSimpleGlass().getFrostedGlassSource();
    }
}
