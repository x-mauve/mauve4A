package app.exteraless.orbit.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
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
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.MainTabsActivity;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

import java.util.ArrayList;
import java.util.EnumSet;

import app.exteraless.OpenExteraConfig;
import app.exteraless.appearance.MainTabsUiHelper;
import app.exteraless.appearance.SecondTab;
import app.exteraless.backup.BackupActions;
import app.exteraless.backup.CloudBackup;
import app.exteraless.badges.ClientMarkSync;
import app.exteraless.badges.OwnBadge;
import app.exteraless.orbit.Orbit;
import app.exteraless.orbit.OrbitAccounts;
import app.exteraless.orbit.OrbitBackup;
import app.exteraless.orbit.OrbitConfig;
import app.exteraless.orbit.OrbitConnections;
import app.exteraless.orbit.OrbitConnector;
import app.exteraless.orbit.OrbitDevice;
import app.exteraless.orbit.ui.OrbitPageRows.Row;
import app.exteraless.services.ui.ServiceButtonsCell;
import app.exteraless.services.ui.ServiceRowCell;
import app.exteraless.settings.OpenExteraSettingsActivity;
import app.exteraless.updater.SupportedVersions;

/** The Mauve Orbit page: a bottom tab with {@code hasMainTabs} in the arguments, a pushed screen without it. */
public class OrbitActivity extends OrbitListActivity implements MainTabsActivity.TabFragmentDelegate {

    private static final int MENU_OTHER = 0;
    private static final int MENU_REFRESH = 1;
    private static final int MENU_SHOW_CONTACTS = 2;
    private static final int MENU_PREFERENCES = 3;
    private static final int MENU_DISCONNECT = 4;

    private static final int ITEM_NOT_NOW = 1;
    private static final int ITEM_AUTO_SAVE = 2;
    private static final int ITEM_MARK = 3;
    private static final int ITEM_BADGE = 4;
    private static final int ITEM_DATA = 5;
    private static final int ITEM_BACKUP_OFF = 6;
    private static final int ITEM_MARK_OFF = 7;
    private static final int ITEM_BADGES_OFF = 8;

    /** How long an answer about the cloud copy is good enough for opening the page again. */
    private static final long CHECK_INTERVAL = 30_000;
    /** A failure can come at once, and the attempt should still be seen. */
    private static final long MIN_RETRY_TIME = 400;

    private ActionBarMenuItem otherItem;
    private OrbitHeroView heroView;
    private ServiceButtonsCell buttonsView;
    private OrbitChoiceCell choiceView;
    private TextView choiceNoteView;
    private TextView outdatedNoteView;
    private OrbitChipsCell comingSoonView;
    private FrameLayout connectView;
    private TextView connectButton;
    private TextView signInNoteView;
    private TextCell backupPitchView;
    private TextCell markPitchView;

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
        public void onForeign(OrbitBackup.Result result) {
            // The card asks which settings to keep
            onResult(result);
        }
    });
    private BackupActions.State backupState = BackupActions.State.IDLE;
    /** The backup account when the running operation began. */
    private long backupStateUserId;
    private boolean connecting;
    /** From the tap on Try again until the answer about the copy. */
    private boolean retrying;
    private boolean retryingConfig;
    private long retriedAt;

    private OrbitPageState state = OrbitPageState.FIRST_LAUNCH;
    /** The last answer about the cloud copy, null while waiting for the first one. */
    private OrbitBackup.Result cloud;
    /** The account that answer is about. */
    private long cloudUserId;
    private long checkedAt;
    private boolean checking;
    private int checks;
    /** News often come several at a time, as after connecting, and one question answers them all. */
    private final Runnable checkAgain = () -> {
        if (isPaused) {
            checkedAt = -CHECK_INTERVAL;
        } else {
            checkCloud(true);
            updateState(true);
        }
    };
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

    /** The screen for a link or a search result. One that needs a connection gives way to this page, which offers to connect. */
    public static BaseFragment forLink(String screen) {
        if ("orbit_mark".equals(screen)) {
            return new OrbitMarkActivity();
        }
        if (OrbitConnections.get().isConnected(UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId())) {
            if ("orbit_backup".equals(screen)) {
                return new OrbitBackupActivity();
            }
            if ("orbit_data".equals(screen)) {
                return new OrbitDataActivity(true);
            }
        }
        return new OrbitActivity();
    }

    @Override
    public boolean onFragmentCreate() {
        hasMainTabs = arguments != null && arguments.getBoolean("hasMainTabs", false);
        return super.onFragmentCreate();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.orbitConfigDidLoad) {
            if (state == OrbitPageState.NO_CONNECTION && cloud == null) {
                // The card stays as it is until the copy answers, or the list would jump twice
                cloud = OrbitBackup.Result.UNKNOWN;
            }
            badgeCheckedAt = -CHECK_INTERVAL;
            if (!isPaused) {
                checkBadge();
            }
        }
        if (id != NotificationCenter.mainUserInfoChanged) {
            AndroidUtilities.cancelRunOnUIThread(checkAgain);
            AndroidUtilities.runOnUIThread(checkAgain);
        }
        updateState(true);
    }

    @Override
    public void onFragmentDestroy() {
        AndroidUtilities.cancelRunOnUIThread(checkAgain);
        super.onFragmentDestroy();
    }

    @Override
    protected CharSequence title() {
        return getString(R.string.OEOrbit);
    }

    @Override
    public View createView(Context context) {
        // The bar style may change while the page is alive, and the view is rebuilt then
        tabsHeight = hasMainTabs ? dp(MainTabsUiHelper.getTabsViewHeightDp()) : 0;
        super.createView(context);
        createMenu();
        updateState(false);
        if (hasMainTabs) {
            // Inside the tabs nobody but the page itself listens to the insets
            ViewCompat.setOnApplyWindowInsetsListener(fragmentView, this::onInsetsInternal);
        }
        return fragmentView;
    }

    private void createMenu() {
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
    }

    /** Without a config nothing is known to be off, so the last known values stay. */
    private static boolean areMarksOn() {
        return Orbit.config() == null || ClientMarkSync.isAvailable();
    }

    private static boolean areBadgesOn() {
        return Orbit.config() == null || OwnBadge.isAvailable();
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        BadgeDTO badge = OwnBadge.lastKnown(getUserConfig().getClientUserId());
        EnumSet<Row> rows = OrbitPageRows.select(state, areMarksOn(), areBadgesOn(), badge != null);
        items.add(UItem.asCustom(heroView, LayoutHelper.WRAP_CONTENT));
        if (rows.contains(Row.WHAT_YOU_GET)) {
            fillFirstLaunch(items);
            return;
        }
        fillCard(items, rows);
        if (rows.contains(Row.OFF_UNTIL_UPDATE)) {
            items.add(UItem.asCustom(outdatedNoteView, LayoutHelper.WRAP_CONTENT));
            items.add(UItem.asShadow(null));
            items.add(UItem.asHeader(getString(R.string.OEOrbitOffUntilUpdate)));
            items.add(ServiceRowCell.Factory.asOff(ITEM_BACKUP_OFF, R.drawable.orbit_cloud_24, getString(R.string.OEOrbitBackup)));
            items.add(ServiceRowCell.Factory.asOff(ITEM_MARK_OFF, R.drawable.msg_exteraless_seal, getString(R.string.OEOrbitMark)));
            items.add(ServiceRowCell.Factory.asOff(ITEM_BADGES_OFF, R.drawable.msg_fave, getString(R.string.OEOrbitBadges)));
        }
        fillHowOthersSeeYou(items, rows, badge);
        if (rows.contains(Row.COMING_SOON)) {
            items.add(UItem.asShadow(null));
            items.add(UItem.asHeader(getString(R.string.OEOrbitComingSoon)));
            items.add(UItem.asCustom(comingSoonView, LayoutHelper.WRAP_CONTENT));
        }
        if (rows.contains(Row.MY_DATA) || rows.contains(Row.MY_DATA_DISABLED)) {
            items.add(UItem.asShadow(null));
            items.add(ServiceRowCell.Factory.asLink(ITEM_DATA, R.drawable.msg_info, getString(R.string.OEOrbitData),
                    getString(rows.contains(Row.MY_DATA) ? R.string.OEOrbitDataInfo : R.string.OEOrbitDataNeeds), null)
                    .setEnabled(rows.contains(Row.MY_DATA)));
        }
    }

    private void fillFirstLaunch(ArrayList<UItem> items) {
        items.add(UItem.asCustom(connectView, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asCustom(signInNoteView, LayoutHelper.WRAP_CONTENT));
        boolean backup = Orbit.config() == null || CloudBackup.isAvailable();
        boolean marks = areMarksOn();
        boolean badges = areBadgesOn();
        if (!backup && !marks && !badges) {
            return;
        }
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.OEOrbitWhatYouGet)));
        if (backup) {
            items.add(UItem.asCustom(backupPitchView, LayoutHelper.WRAP_CONTENT));
        }
        if (marks) {
            items.add(UItem.asCustom(markPitchView, LayoutHelper.WRAP_CONTENT));
        }
        if (badges) {
            items.add(ServiceRowCell.Factory.asLink(ITEM_BADGE, R.drawable.msg_fave, getString(R.string.OEOrbitBadges),
                    getString(R.string.OEOrbitBadgesPitch), null));
        }
    }

    /** What belongs to the backup card. */
    private void fillCard(ArrayList<UItem> items, EnumSet<Row> rows) {
        if (state == OrbitPageState.CONFLICT) {
            items.add(UItem.asCustom(choiceView, LayoutHelper.WRAP_CONTENT));
            items.add(UItem.asCustom(choiceNoteView, LayoutHelper.WRAP_CONTENT));
        } else if (state != OrbitPageState.CHECKING && state != OrbitPageState.BACKUP_OFF) {
            items.add(UItem.asCustom(buttonsView, LayoutHelper.WRAP_CONTENT));
        }
        if (rows.contains(Row.NOT_NOW)) {
            items.add(UItem.asButton(ITEM_NOT_NOW, getString(R.string.OEOrbitNotNow)).accent().setEnabled(isIdle()));
        }
        if (rows.contains(Row.AUTO_SAVE)) {
            boolean on = CloudBackup.isAutoSync();
            int info = state == OrbitPageState.SAVED_ELSEWHERE && !on ? R.string.OEOrbitAutoSaveHere
                    : state == OrbitPageState.NO_CONNECTION && on ? R.string.OEOrbitAutoSaveWaits : R.string.OEOrbitAutoSaveInfo;
            items.add(ServiceRowCell.Factory.asSwitch(ITEM_AUTO_SAVE, R.drawable.orbit_auto_save_24, getString(R.string.OEOrbitAutoSave),
                    getString(info), on));
        }
    }

    private void fillHowOthersSeeYou(ArrayList<UItem> items, EnumSet<Row> rows, BadgeDTO badge) {
        boolean markSwitch = rows.contains(Row.MARK_SWITCH);
        boolean markValue = rows.contains(Row.MARK_VALUE);
        if (!markSwitch && !markValue && !rows.contains(Row.BADGE)) {
            return;
        }
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.OEOrbitHowOthers)));
        if (markSwitch) {
            boolean several = CloudBackup.accounts().size() > 1;
            items.add(ServiceRowCell.Factory.asSwitchAndLink(ITEM_MARK, R.drawable.msg_exteraless_seal, getString(R.string.OEOrbitMark),
                    getString(several ? R.string.OEOrbitMarkInfoAll : R.string.OEOrbitMarkInfo), OpenExteraConfig.showClientMark.Bool()));
        } else if (markValue) {
            // What the server shows, which the switch may be ahead of
            boolean shown = ClientMarkSync.isShown(getUserConfig().getClientUserId());
            items.add(ServiceRowCell.Factory.asValue(ITEM_MARK, R.drawable.msg_exteraless_seal, getString(R.string.OEOrbitMark),
                    getString(shown ? R.string.OEOrbitMarkStill : R.string.OEOrbitMarkHidden),
                    getString(shown ? R.string.NotificationsOn : R.string.NotificationsOff)));
        }
        if (rows.contains(Row.BADGE) && state == OrbitPageState.NO_CONNECTION) {
            items.add(ServiceRowCell.Factory.asValue(ITEM_BADGE, R.drawable.msg_fave, getString(R.string.OEOrbitBadge),
                    getString(R.string.OEOrbitBadgeLast), badge.getText()));
        } else if (rows.contains(Row.BADGE)) {
            items.add(ServiceRowCell.Factory.asLink(ITEM_BADGE, R.drawable.msg_fave, getString(R.string.OEOrbitBadge),
                    getString(R.string.OEOrbitBadgeInfo), badge.getText()));
        }
    }

    @Override
    protected void onItemClick(UItem item, View view, int position, float x, float y) {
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
        } else if (item.id == ITEM_DATA) {
            presentFragment(new OrbitDataActivity());
        } else if (item.id == ITEM_BADGE || item.id == ITEM_MARK && !((ServiceRowCell) view).isOnSwitch(x)) {
            presentFragment(new OrbitMarkActivity());
        } else if (item.id == ITEM_MARK) {
            OpenExteraConfig.showClientMark.toggleConfigBool();
            ClientMarkSync.onSwitchChanged();
            updateState(true);
        }
    }

    private boolean isIdle() {
        return backupState == BackupActions.State.IDLE;
    }

    @Override
    protected void createViews(Context context) {
        heroView = new OrbitHeroView(context, getResourceProvider());
        buttonsView = new ServiceButtonsCell(context, getResourceProvider());
        choiceView = new OrbitChoiceCell(context, getResourceProvider());
        choiceView.setListeners(() -> {
            if (isIdle()) {
                backupActions.askAndRestore();
            }
        }, () -> {
            if (isIdle()) {
                backupActions.replace();
            }
        });
        choiceNoteView = createNote(context);
        outdatedNoteView = createNote(context);
        outdatedNoteView.setText(getString(R.string.OEOrbitOutdatedNote));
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

        signInNoteView = createNote(context);
        signInNoteView.setText(getString(R.string.OEOrbitSignInNote));

        backupPitchView = createPitch(context, R.drawable.orbit_cloud_24, R.string.OEOrbitBackup);
        backupPitchView.setSubtitle(getString(R.string.OEOrbitBackupPitch));
        markPitchView = createPitch(context, R.drawable.msg_exteraless_seal, R.string.OEOrbitMark);
    }

    private TextView createNote(Context context) {
        TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        view.setPadding(dp(21), dp(14), dp(21), dp(14));
        view.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        ThemeBind.textColor(view, Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider());
        return view;
    }

    /** A row that only tells something, so it is a plain view the list doesn't make clickable. */
    private TextCell createPitch(Context context, int icon, int title) {
        TextCell cell = new TextCell(context, getResourceProvider());
        cell.heightDp = 64;
        cell.setTextAndIcon(getString(title), icon, true);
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

    @Override
    protected void update() {
        updateState(true);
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
        updateChoice();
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
        OrbitHeroView.Look look = OrbitHeroView.Look.SAVED;
        int icon = R.drawable.orbit_cloud_24;
        switch (state) {
            case OUTDATED:
                status = R.string.OEOrbitUpdateNeeded;
                title = R.string.OEOrbitOutdated;
                text = outdatedText();
                look = OrbitHeroView.Look.MUTED;
                icon = R.drawable.orbit_restore_24;
                break;
            case FIRST_LAUNCH:
                status = R.string.OEOrbitNotConnected;
                title = R.string.OEOrbitConnectTitle;
                text = getString(R.string.OEOrbitConnectText);
                look = OrbitHeroView.Look.DETACHED;
                break;
            case NO_CONNECTION:
                status = R.string.OEOrbitNoConnection;
                title = R.string.OEOrbitUnreachable;
                text = unreachableText();
                look = OrbitHeroView.Look.MUTED;
                icon = R.drawable.orbit_cloud_off_24;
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
                text = getString(R.string.OEOrbitConflictText);
                look = OrbitHeroView.Look.ATTENTION;
                break;
            case EMPTY:
                title = R.string.OEOrbitEmpty;
                text = getString(R.string.OEOrbitEmptyText);
                break;
            default:
                title = R.string.OEOrbitSaved;
                text = describeCopy(cloud.updatedAt, deviceOf(cloud));
                break;
        }
        if (backupState == BackupActions.State.SAVING) {
            title = R.string.OEOrbitSaving;
        } else if (backupState == BackupActions.State.RESTORING) {
            title = R.string.OECloudRestoring;
        }
        if (state != OrbitPageState.FIRST_LAUNCH && hasBackup() && CloudBackup.account() != currentAccount) {
            String keptIn = LocaleController.formatString(R.string.OEOrbitKeptIn,
                    UserObject.getUserName(UserConfig.getInstance(CloudBackup.account()).getCurrentUser()));
            text = TextUtils.isEmpty(text) ? keptIn : text + "\n" + keptIn;
        }
        heroView.setAccount(user, getString(status));
        heroView.setLook(look);
        heroView.setIcon(icon);
        boolean opens = state == OrbitPageState.SAVED || state == OrbitPageState.SAVED_ELSEWHERE
                || state == OrbitPageState.EMPTY || state == OrbitPageState.CONFLICT;
        heroView.setOnOpen(opens ? () -> presentFragment(new OrbitBackupActivity()) : null);
        heroView.setTexts(getString(title), text);
    }

    private void updateButtons() {
        buttonsView.setSecondary(null, 0, null);
        switch (state) {
            case OUTDATED:
            case NEWER_FORMAT:
                buttonsView.setPrimary(getString(R.string.OEOrbitGetUpdate), R.drawable.orbit_restore_24, () -> SupportedVersions.openRelease(getContext()));
                break;
            case NO_CONNECTION:
                buttonsView.setPrimary(getString(R.string.OEOrbitTryAgain), R.drawable.orbit_auto_save_24, this::retry);
                buttonsView.setSecondary(getString(R.string.OEOrbitRestore), R.drawable.orbit_restore_24, backupActions::askAndRestore);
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
        boolean unreachable = state == OrbitPageState.NO_CONNECTION;
        buttonsView.setEnabled(isIdle() && !(unreachable && checking), isIdle() && !unreachable);
        buttonsView.setLoading(unreachable && retrying);
    }

    private void updateChoice() {
        if (state == OrbitPageState.CONFLICT) {
            choiceView.setCloud(deviceOf(cloud), cloud.updatedAt);
            choiceView.setLocal(OrbitDevice.name(), CloudBackup.lastChanged());
            String note = getString(R.string.OEOrbitConflictNote);
            choiceNoteView.setText(CloudBackup.isAutoSync() ? note + " " + getString(R.string.OEOrbitConflictPaused) : note);
        }
        choiceView.setEnabled(isIdle());
    }

    /** Name of the device that made the copy in Orbit, null when unknown. */
    static String deviceOf(OrbitBackup.Result cloud) {
        // An own copy isn't downloaded, so its answer has no name
        return cloud.deviceName == null && cloud.own ? CloudBackup.lastDevice() : cloud.deviceName;
    }

    static String describeCopy(long date, String device) {
        if (date <= 0) {
            return device != null ? device : "";
        }
        String time = BackupActions.formatDate(date);
        time = time.substring(0, 1).toUpperCase() + time.substring(1);
        return device != null ? LocaleController.formatString(R.string.OEOrbitSavedFrom, time, device) : time;
    }

    static String unreachableText() {
        long saved = CloudBackup.lastSynced();
        String text = saved > 0 ? LocaleController.formatString(R.string.OEOrbitLastSaved, BackupActions.formatDate(saved)) : "";
        if (CloudBackup.isAutoSync()) {
            text += (text.isEmpty() ? "" : " ") + getString(R.string.OEOrbitChangesWait);
        }
        return text;
    }

    static String outdatedText() {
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

    /** @param force ask even if the last answer is fresh */
    private void checkCloud(boolean force) {
        if (force) {
            AndroidUtilities.cancelRunOnUIThread(checkAgain);
        }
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
            finishRetry();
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
        finishRetry();
        updateState(true);
    }

    private void checkBadge() {
        if (SystemClock.elapsedRealtime() - badgeCheckedAt >= CHECK_INTERVAL && isConnected()) {
            badgeCheckedAt = SystemClock.elapsedRealtime();
            OwnBadge.refresh(getUserConfig().getClientUserId());
        }
    }

    private void retry() {
        if (retrying) {
            return;
        }
        retrying = true;
        retryingConfig = true;
        retriedAt = SystemClock.elapsedRealtime();
        liftRefusals();
        updateState(true);
        Orbit.refreshNow(success -> {
            retryingConfig = false;
            checkCloud(true);
            finishRetry();
            updateState(true);
        });
    }

    /** Otherwise a login that failed once would fail without asking until the app restarts. */
    private void liftRefusals() {
        OrbitAccounts.tryAgain(getUserConfig().getClientUserId());
        OrbitAccounts.tryAgain(backupUserId());
    }

    private void finishRetry() {
        if (!retrying || retryingConfig || checking) {
            return;
        }
        long left = retriedAt + MIN_RETRY_TIME - SystemClock.elapsedRealtime();
        if (left > 0) {
            AndroidUtilities.runOnUIThread(this::finishRetry, left);
            return;
        }
        retrying = false;
        updateState(true);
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
        liftRefusals();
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
    public boolean drawEdgeNavigationBar() {
        return !hasMainTabs;
    }

    @Override
    protected boolean hasBackButton() {
        return !hasMainTabs;
    }

    @Override
    protected int bottomOverlay() {
        return tabsHeight + miniPlayerPadding;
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

    @Override
    public GlassSourceRenderNode getGlassSource() {
        return getBaseSimpleGlass().getGlassSource();
    }

    @Override
    public GlassSourceRenderNode getFrostedGlassSource() {
        return getBaseSimpleGlass().getFrostedGlassSource();
    }
}
