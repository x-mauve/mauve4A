package app.exteraless.orbit.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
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
import com.exteragram.messenger.api.dto.BadgeDTO;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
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
import app.exteraless.badges.ClientMarkSync;
import app.exteraless.badges.OwnBadge;
import app.exteraless.orbit.Orbit;
import app.exteraless.orbit.OrbitBackup;
import app.exteraless.orbit.OrbitConfig;
import app.exteraless.orbit.OrbitConnections;
import app.exteraless.orbit.OrbitConnector;
import app.exteraless.settings.OpenExteraCloudActivity;
import app.exteraless.settings.OpenExteraSettingsActivity;
import app.exteraless.updater.SupportedVersions;

/** The Mauve Orbit page: a bottom tab with {@code hasMainTabs} in the arguments, a pushed screen without it. */
public class OrbitActivity extends BaseFragment implements MainTabsActivity.TabFragmentDelegate, NotificationCenter.NotificationCenterDelegate {

    private static final int MENU_OTHER = 0;
    private static final int MENU_REFRESH = 1;
    private static final int MENU_SHOW_CONTACTS = 2;
    private static final int MENU_PREFERENCES = 3;
    private static final int MENU_DISCONNECT = 4;

    private static final int ITEM_NOT_NOW = 1;
    private static final int ITEM_AUTO_SAVE = 2;
    private static final int ITEM_MARK = 3;
    private static final int ITEM_BADGE = 4;

    /** How long an answer about the cloud copy is good enough for opening the page again. */
    private static final long CHECK_INTERVAL = 30_000;

    private ActionBarMenuItem otherItem;
    private UniversalRecyclerView listView;
    private OrbitHeroView heroView;
    private OrbitButtonsCell buttonsView;
    private OrbitChipsCell comingSoonView;
    private FrameLayout connectView;
    private TextView connectButton;
    private TextView signInNoteView;
    private TextCell backupPitchView;
    private TextCell markPitchView;
    private TextCell badgesPitchView;

    private final BackupActions backupActions = new BackupActions(this, new BackupActions.Listener() {
        @Override
        public void onStateChanged(BackupActions.State state) {
            backupState = state;
            if (state != BackupActions.State.IDLE) {
                backupStateUserId = backupUserId();
            }
            updateState(true);
        }

        @Override
        public void onResult(OrbitBackup.Result result) {
            if (backupUserId() == backupStateUserId) {
                setCloud(result);
            }
        }

        @Override
        public boolean onForeign(OrbitBackup.Result result) {
            // The card asks which settings to keep
            onResult(result);
            return true;
        }
    });
    private BackupActions.State backupState = BackupActions.State.IDLE;
    /** The backup account when the running operation began. */
    private long backupStateUserId;
    private boolean connecting;
    private boolean retrying;

    private OrbitPageState state = OrbitPageState.FIRST_LAUNCH;
    /** The last answer about the cloud copy, null while waiting for the first one. */
    private OrbitBackup.Result cloud;
    /** The account that answer is about. */
    private long cloudUserId;
    private long checkedAt;
    private boolean checking;
    private int checks;
    private long badgeCheckedAt = -CHECK_INTERVAL;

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
        if (id == NotificationCenter.orbitConfigDidLoad) {
            // Otherwise an old failure could hide that the backup is switched off
            cloud = null;
            badgeCheckedAt = -CHECK_INTERVAL;
            if (!isPaused) {
                checkBadge();
            }
        }
        if (id != NotificationCenter.mainUserInfoChanged) {
            if (isPaused) {
                checkedAt = -CHECK_INTERVAL;
            } else {
                checkCloud(true);
            }
        }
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
        if (state != OrbitPageState.FIRST_LAUNCH) {
            fillCard(items);
            fillHowOthersSeeYou(items);
            if (state != OrbitPageState.OUTDATED) {
                items.add(UItem.asShadow(null));
                items.add(UItem.asHeader(getString(R.string.OEOrbitComingSoon)));
                items.add(UItem.asCustom(comingSoonView, LayoutHelper.WRAP_CONTENT));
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

    /** What belongs to the backup card. */
    private void fillCard(ArrayList<UItem> items) {
        if (state != OrbitPageState.CHECKING && state != OrbitPageState.BACKUP_OFF) {
            items.add(UItem.asCustom(buttonsView, LayoutHelper.WRAP_CONTENT));
        }
        switch (state) {
            case CONFLICT:
                items.add(UItem.asButton(ITEM_NOT_NOW, getString(R.string.OEOrbitNotNow)).accent());
                break;
            case SAVED:
            case SAVED_ELSEWHERE:
            case EMPTY:
            case CHECKING:
            case NO_CONNECTION:
                items.add(OrbitRowCell.Factory.asSwitch(ITEM_AUTO_SAVE, R.drawable.orbit_auto_save_24, getString(R.string.OEOrbitAutoSave),
                        getString(state == OrbitPageState.SAVED_ELSEWHERE ? R.string.OEOrbitAutoSaveHere : R.string.OEOrbitAutoSaveInfo),
                        CloudBackup.isAutoSync()));
                break;
        }
    }

    private void fillHowOthersSeeYou(ArrayList<UItem> items) {
        BadgeDTO badge = isConnected() && OwnBadge.isAvailable() ? OwnBadge.lastKnown(getUserConfig().getClientUserId()) : null;
        boolean mark = isConnected() && ClientMarkSync.isAvailable();
        if (!mark && badge == null) {
            return;
        }
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.OEOrbitHowOthers)));
        if (mark) {
            boolean several = CloudBackup.accounts().size() > 1;
            items.add(OrbitRowCell.Factory.asSwitch(ITEM_MARK, R.drawable.msg_exteraless_seal, getString(R.string.OEOrbitMark),
                    getString(several ? R.string.OEOrbitMarkInfoAll : R.string.OEOrbitMarkInfo), OpenExteraConfig.showClientMark.Bool()));
        }
        if (badge != null) {
            items.add(OrbitRowCell.Factory.asValue(ITEM_BADGE, R.drawable.msg_fave, getString(R.string.OEOrbitBadge),
                    getString(R.string.OEOrbitBadgeInfo), badge.getText()));
        }
    }

    private void onItemClick(UItem item) {
        if (item.id == ITEM_NOT_NOW && isIdle()) {
            CloudBackup.setAutoSync(false);
            updateState(true);
        } else if (item.id == ITEM_AUTO_SAVE && isIdle()) {
            if (CloudBackup.isAutoSync()) {
                CloudBackup.setAutoSync(false);
                updateState(true);
            } else {
                CloudBackup.setAutoSync(true);
                backupActions.save();
            }
        } else if (item.id == ITEM_MARK) {
            OpenExteraConfig.showClientMark.toggleConfigBool();
            ClientMarkSync.onSwitchChanged();
            updateState(true);
        }
    }

    private boolean isIdle() {
        return backupState == BackupActions.State.IDLE;
    }

    private void createStateViews(Context context) {
        heroView = new OrbitHeroView(context, getResourceProvider());
        buttonsView = new OrbitButtonsCell(context, getResourceProvider());
        comingSoonView = new OrbitChipsCell(context, getResourceProvider());
        comingSoonView.addChip(R.drawable.orbit_lock_24, getString(R.string.OEOrbitSoonEncryption));
        comingSoonView.addChip(R.drawable.orbit_restore_24, getString(R.string.OEOrbitSoonUpdates));
        comingSoonView.addChip(R.drawable.orbit_crash_24, getString(R.string.OEOrbitSoonCrashes));
        comingSoonView.addChip(R.drawable.orbit_plugin_24, getString(R.string.OEOrbitSoonPlugins));
        comingSoonView.addChip(R.drawable.orbit_sticker_24, getString(R.string.OEOrbitSoonStickers));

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
        if (backupUserId() != cloudUserId) {
            // The other account's copy must not show up even for a moment, the check is on its way
            cloud = null;
        }
        boolean connected = isConnected();
        state = OrbitPageState.select(Orbit.isBelowMinimumVersion(), connected, Orbit.config() != null,
                hasBackup(), cloud != null ? cloud.status : null, cloud != null && cloud.own, CloudBackup.isClaiming());
        updateHero(user);
        updateButtons();
        connectButton.setText(connecting ? getString(R.string.OEOrbitConnecting)
                : LocaleController.formatString(R.string.OEOrbitConnectAs, UserObject.getUserName(user)));
        connectButton.setEnabled(!connecting);
        connectButton.setAlpha(connecting ? 0.6f : 1f);
        markPitchView.setSubtitle(getString(OpenExteraConfig.showClientMark.Bool() ? R.string.OEOrbitMarkPitch : R.string.OEOrbitMarkOff));
        otherItem.setSubItemShown(MENU_DISCONNECT, connected && !Orbit.isBelowMinimumVersion());
        listView.adapter.update(animated);
    }

    private void updateHero(TLRPC.User user) {
        int status = R.string.OEOrbitConnected;
        int title;
        CharSequence text = "";
        boolean detached = false;
        switch (state) {
            case OUTDATED:
                status = R.string.OEOrbitUpdateNeeded;
                title = R.string.OEOrbitOutdated;
                text = outdatedText();
                detached = true;
                break;
            case FIRST_LAUNCH:
                status = R.string.OEOrbitNotConnected;
                title = R.string.OEOrbitConnectTitle;
                text = getString(R.string.OEOrbitConnectText);
                detached = true;
                break;
            case NO_CONNECTION:
                status = R.string.OEOrbitNoConnection;
                title = R.string.OEOrbitUnreachable;
                text = unreachableText();
                detached = true;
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
            case CONFLICT:
                title = R.string.OEOrbitConflict;
                text = conflictText();
                break;
            case EMPTY:
                title = R.string.OEOrbitEmpty;
                text = getString(R.string.OEOrbitEmptyText);
                break;
            default:
                title = R.string.OEOrbitSaved;
                text = describeCopy(cloud.updatedAt, cloudDevice());
                break;
        }
        if (backupState == BackupActions.State.SAVING) {
            title = R.string.OEOrbitSaving;
        } else if (backupState == BackupActions.State.RESTORING) {
            title = R.string.OECloudRestoring;
        }
        boolean opens = state != OrbitPageState.FIRST_LAUNCH && hasBackup();
        if (opens && CloudBackup.account() != currentAccount) {
            String keptIn = LocaleController.formatString(R.string.OEOrbitKeptIn,
                    UserObject.getUserName(UserConfig.getInstance(CloudBackup.account()).getCurrentUser()));
            text = TextUtils.isEmpty(text) ? keptIn : text + "\n" + keptIn;
        }
        heroView.setAccount(user, getString(status));
        heroView.setLook(detached ? OrbitHeroView.Look.DETACHED : OrbitHeroView.Look.SAVED);
        heroView.setOnOpen(opens ? () -> presentFragment(new OpenExteraCloudActivity()) : null);
        heroView.setTexts(getString(title), text);
    }

    private void updateButtons() {
        buttonsView.setSecondary(null, 0, null);
        switch (state) {
            case OUTDATED:
            case NEWER_FORMAT:
                buttonsView.setPrimary(getString(R.string.OEOrbitGetUpdate), 0, () -> SupportedVersions.openRelease(getContext()));
                break;
            case NO_CONNECTION:
                buttonsView.setPrimary(getString(R.string.OEOrbitTryAgain), 0, this::retry);
                break;
            case CONFLICT:
                buttonsView.setPrimary(getString(R.string.OEOrbitUseCloud), 0, backupActions::askAndRestore);
                buttonsView.setSecondary(getString(R.string.OEOrbitUseLocal), 0, backupActions::replace);
                break;
            case EMPTY:
                buttonsView.setPrimary(getString(R.string.OEOrbitSaveNow), R.drawable.orbit_save_24, backupActions::save);
                break;
            case SAVED:
            case SAVED_ELSEWHERE:
                buttonsView.setPrimary(getString(R.string.OEOrbitSaveNow), R.drawable.orbit_save_24, backupActions::save);
                buttonsView.setSecondary(getString(R.string.OEOrbitRestore), R.drawable.orbit_restore_24, backupActions::askAndRestore);
                break;
        }
        boolean enabled = isIdle() && !(state == OrbitPageState.NO_CONNECTION && (retrying || checking));
        buttonsView.setEnabled(enabled, enabled);
    }

    /** Model of the device that made the copy in Orbit, null when unknown. */
    private String cloudDevice() {
        // An own copy isn't downloaded, so its answer has no name
        return cloud.deviceName == null && cloud.own ? CloudBackup.lastDevice() : cloud.deviceName;
    }

    private static String describeCopy(long date, String device) {
        if (date <= 0) {
            return device != null ? device : "";
        }
        String time = BackupActions.formatDate(date);
        time = time.substring(0, 1).toUpperCase() + time.substring(1);
        return device != null ? LocaleController.formatString(R.string.OEOrbitSavedFrom, time, device) : time;
    }

    private String conflictText() {
        return getString(R.string.OEOrbitConflictText)
                + describeChoice(R.string.OEOrbitUseCloud, describeCopy(cloud.updatedAt, cloudDevice()))
                + describeChoice(R.string.OEOrbitUseLocal, describeCopy(CloudBackup.lastChanged(), Build.MODEL));
    }

    private static String describeChoice(int title, String copy) {
        return copy.isEmpty() ? "" : "\n" + getString(title) + ": " + copy;
    }

    private static String unreachableText() {
        long saved = CloudBackup.lastSynced();
        String text = saved > 0 ? LocaleController.formatString(R.string.OEOrbitLastSaved, BackupActions.formatDate(saved)) : "";
        if (CloudBackup.isAutoSync()) {
            text += (text.isEmpty() ? "" : " ") + getString(R.string.OEOrbitChangesWait);
        }
        return text;
    }

    private static String outdatedText() {
        OrbitConfig config = Orbit.config();
        if (config == null || config.minimum == null || TextUtils.isEmpty(config.minimum.name)) {
            return getString(R.string.OEUpdateRequiredTitle);
        }
        return LocaleController.formatString(R.string.OEOrbitOutdatedText, BuildConfig.MAUVE_VERSION_STRING, config.minimum.name);
    }

    // ---- The copy in Orbit ----

    /** Whether there is a backup to look at: it is switched on, and an account is there to hold it. */
    private static boolean hasBackup() {
        return CloudBackup.isAvailable() && CloudBackup.account() >= 0;
    }

    private static long backupUserId() {
        int account = CloudBackup.account();
        return account >= 0 ? UserConfig.getInstance(account).getClientUserId() : 0;
    }

    /** @param force ask even if the last answer is fresh */
    private void checkCloud(boolean force) {
        long userId = backupUserId();
        if (userId != cloudUserId) {
            cloudUserId = userId;
            cloud = null;
            force = true;
        }
        if (!isConnected() || !hasBackup()) {
            // Whatever is on its way isn't about this page anymore
            checks++;
            checking = false;
            cloud = null;
            return;
        }
        if (!force && (checking || cloud != null && SystemClock.elapsedRealtime() - checkedAt < CHECK_INTERVAL)) {
            return;
        }
        int check = ++checks;
        checking = true;
        CloudBackup.check(result -> {
            if (check != checks) {
                return;
            }
            if (backupUserId() != userId) {
                checkCloud(true);
                updateState(true);
                return;
            }
            setCloud(result != null ? result : OrbitBackup.Result.UNKNOWN);
        });
    }

    private void setCloud(OrbitBackup.Result result) {
        // Answers that are still on their way know less than this one
        checks++;
        checking = false;
        checkedAt = SystemClock.elapsedRealtime();
        cloud = result;
        updateState(true);
    }

    private void checkBadge() {
        if (SystemClock.elapsedRealtime() - badgeCheckedAt >= CHECK_INTERVAL && isConnected()) {
            badgeCheckedAt = SystemClock.elapsedRealtime();
            OwnBadge.refresh(getUserConfig().getClientUserId());
        }
    }

    private void retry() {
        retrying = true;
        updateState(true);
        Orbit.refreshNow(success -> {
            retrying = false;
            checkCloud(true);
            updateState(true);
        });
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
            badgeCheckedAt = -CHECK_INTERVAL;
            checkBadge();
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
        CloudBackup.check(result -> {
            // The person may have been faster, and the switch may have moved while the answer was on its way
            if (result == null || !isIdle()) {
                return;
            }
            // Saving meets the copy from another device again, and the card asks which settings to keep
            if (OrbitConnector.backupStep(true, CloudBackup.isAutoSync(), result.status, result.own) != OrbitConnector.BackupStep.NOTHING) {
                backupActions.save();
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
            checkCloud(true);
            badgeCheckedAt = -CHECK_INTERVAL;
            checkBadge();
            updateState(true);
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
        checkCloud(false);
        checkBadge();
        updateState(false);
        if (!hasMainTabs) {
            OrbitTabHint.onOpened();
        }
    }

    // As a tab the page is resumed ahead of time, before anybody sees it
    @Override
    public void onParentTabAppear() {
        checkCloud(false);
        checkBadge();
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
