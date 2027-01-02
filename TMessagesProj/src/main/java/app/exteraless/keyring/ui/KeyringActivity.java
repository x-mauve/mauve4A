package app.exteraless.keyring.ui;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;

import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;

import app.exteraless.keyring.Keyring;
import app.exteraless.keyring.KeyringMode;
import app.exteraless.keyring.KeyringProtection;
import app.exteraless.keyring.KeyringSnapshot;
import app.exteraless.keyring.KeyringWarning;
import app.exteraless.services.ui.ServiceButtonsCell;
import app.exteraless.services.ui.ServiceChipsCell;
import app.exteraless.services.ui.ServiceListActivity;
import app.exteraless.services.ui.ServiceRowCell;

/** The Mauve Keyring page: a bottom tab with {@code hasMainTabs} in the arguments, a pushed screen without it. */
public class KeyringActivity extends ServiceListActivity implements NotificationCenter.NotificationCenterDelegate {

    /** What needs a confirmation or a sheet. */
    enum Action { ADD, SHOW, REPLACE, OPEN_ACCOUNT, REMOVE, CLEAR, PROTECT }

    private static final int MENU_OTHER = 0;
    private static final int MENU_HISTORY = 1;
    private static final int MENU_ABOUT = 2;
    private static final int MENU_GAP = 3;
    private static final int MENU_REMOVE = 4;
    private static final int MENU_CLEAR = 5;

    private static final int ITEM_PITCH_ENTERS = 1;
    private static final int ITEM_PITCH_STAYS = 2;
    private static final int ITEM_PITCH_OPENS = 3;
    private static final int ITEM_ACCOUNT = 4;
    private static final int ITEM_PAUSE = 5;
    private static final int ITEM_HISTORY = 6;
    private static final int ITEM_ABOUT = 7;

    // Gaps without ids look the same to the list. It takes them for moved ones when the state changes, and crashes
    private static final int GAP_WARNING = 1;
    private static final int GAP_PITCH = 2;
    private static final int GAP_OTHERS = 3;
    private static final int GAP_CONFIRMATION = 4;
    private static final int GAP_HISTORY = 5;
    private static final int GAP_COMING_SOON = 6;
    private static final int GAP_ABOUT = 7;

    private KeyringSnapshot snapshot;
    private KeyringPageRows rows;

    private ActionBarMenuItem otherItem;
    private KeyringWarningCell warningView;
    private KeyringHeroView heroView;
    private KeyringNoteCell rejectedView;
    private KeyringModePicker modeView;
    private ServiceButtonsCell buttonsView;
    private KeyringConfirmCell confirmView;
    private KeyringNoteCell pluginsView;
    private ServiceChipsCell comingSoonView;

    public KeyringActivity() {
        this(null);
    }

    public KeyringActivity(Bundle args) {
        super(args);
    }

    @Override
    public boolean onFragmentCreate() {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.keyringDidChange);
        getNotificationCenter().addObserver(this, NotificationCenter.mainUserInfoChanged);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.keyringDidChange);
        getNotificationCenter().removeObserver(this, NotificationCenter.mainUserInfoChanged);
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        update();
    }

    @Override
    public void onResume() {
        super.onResume();
        Keyring.get().checkLock();
        update();
    }

    @Override
    protected CharSequence title() {
        return getString(R.string.OEKeyring);
    }

    @Override
    public View createView(Context context) {
        super.createView(context);
        createMenu();
        show(false);
        return fragmentView;
    }

    private void createMenu() {
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_HISTORY) {
                    presentFragment(new KeyringHistoryActivity());
                } else if (id == MENU_ABOUT) {
                    presentFragment(new KeyringAboutActivity());
                } else if (id == MENU_REMOVE) {
                    onAction(Action.REMOVE, snapshot.current());
                } else if (id == MENU_CLEAR) {
                    onAction(Action.CLEAR, snapshot.current());
                }
            }
        });

        otherItem = simpleActionBar.createMenu().addItem(MENU_OTHER, R.drawable.ic_ab_other);
        otherItem.setContentDescription(getString(R.string.AccDescrMoreOptions));
        otherItem.addSubItem(MENU_HISTORY, R.drawable.aether_history_24, getString(R.string.OEKeyringHistory));
        otherItem.addSubItem(MENU_ABOUT, R.drawable.aether_info_24, getString(R.string.OEKeyringAbout));
        otherItem.addColoredGap(MENU_GAP);
        otherItem.addSubItem(MENU_REMOVE, R.drawable.keyring_remove_24, getString(R.string.OEKeyringRemove))
                .setColorKeys(Theme.key_text_RedRegular, Theme.key_text_RedRegular);
        otherItem.addSubItem(MENU_CLEAR, R.drawable.keyring_remove_24, getString(R.string.OEKeyringClear))
                .setColorKeys(Theme.key_text_RedRegular, Theme.key_text_RedRegular);
    }

    @Override
    protected void createViews(Context context) {
        Theme.ResourcesProvider resources = getResourceProvider();
        warningView = new KeyringWarningCell(context, resources, () -> onAction(Action.PROTECT, snapshot.current()));
        heroView = new KeyringHeroView(context, resources);
        rejectedView = new KeyringNoteCell(context, resources, R.drawable.keyring_attention_24,
                getString(R.string.OEKeyringRejectedNote), true);
        modeView = new KeyringModePicker(context, resources);
        modeView.setOnPick(mode -> Keyring.get().setMode(snapshot.current().userId(), mode));
        buttonsView = new ServiceButtonsCell(context, resources);
        confirmView = new KeyringConfirmCell(context, resources);
        confirmView.setOnChange(confirm -> Keyring.get().setConfirm(confirm));
        pluginsView = new KeyringNoteCell(context, resources, R.drawable.orbit_plugin_24,
                getString(R.string.OEKeyringPlugins), false);
        comingSoonView = new ServiceChipsCell(context, resources);
        comingSoonView.addChip(R.drawable.keyring_recovery_24, getString(R.string.OEKeyringRecovery));
        comingSoonView.addChip(R.drawable.aether_lock_24, getString(R.string.OEKeyringSecrets));
        comingSoonView.addChip(R.drawable.aether_sync_24, getString(R.string.OEKeyringSync));
        for (View view : new View[]{warningView, heroView, rejectedView, modeView, buttonsView, confirmView, pluginsView, comingSoonView}) {
            followTheme(view);
        }
    }

    /** A change of the theme passes by a row that is off the screen, so the row looks again when it comes back. */
    private static void followTheme(View view) {
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                ((Theme.Colorable) v).updateColors();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
            }
        });
    }

    @Override
    protected void update() {
        show(true);
    }

    /** Takes a new snapshot and puts it on the page. */
    private void show(boolean animated) {
        if (listView == null) {
            return;
        }
        boolean warned = rows == null || rows.warning() != KeyringWarning.NONE;
        snapshot = Keyring.get().snapshot(currentAccount);
        rows = KeyringPageRows.of(snapshot);
        KeyringSnapshot.Account current = snapshot.current();

        if (rows.warning() != KeyringWarning.NONE) {
            warningView.set(rows.warning());
        }
        heroView.set(rows, current, firstSaved(), animated);
        if (rows.modes()) {
            modeView.set(current.mode(), !rows.modesEnabled(), animated);
        }
        setButtons(current);
        if (rows.confirmation()) {
            confirmView.set(snapshot.confirm());
        }
        otherItem.setSubItemShown(MENU_REMOVE, current.saved());
        otherItem.setSubItemShown(MENU_CLEAR, snapshot.hasPhrases());
        otherItem.setSubItemShown(MENU_GAP, current.saved() || snapshot.hasPhrases());
        listView.adapter.update(animated);
        if (!warned && rows.warning() != KeyringWarning.NONE) {
            // The list stays at the hero, and the new card would be above the screen
            listView.scrollToPosition(0);
        }
    }

    /** The account of the second key. */
    private KeyringSnapshot.Account firstSaved() {
        for (KeyringSnapshot.Account other : snapshot.others()) {
            if (other.saved()) {
                return other;
            }
        }
        return null;
    }

    private void setButtons(KeyringSnapshot.Account current) {
        switch (rows.buttons()) {
            case SHOW_AND_REPLACE:
                buttonsView.setPrimary(getString(R.string.OEKeyringShow), R.drawable.keyring_show_24,
                        () -> onAction(Action.SHOW, current));
                buttonsView.setSecondary(getString(R.string.OEKeyringReplace), R.drawable.keyring_edit_24,
                        () -> onAction(Action.REPLACE, current));
                buttonsView.setFilled(false, false);
                break;
            case SHOW_AND_NEW:
                buttonsView.setPrimary(getString(R.string.OEKeyringShow), R.drawable.keyring_show_24,
                        () -> onAction(Action.SHOW, current));
                buttonsView.setSecondary(getString(R.string.OEKeyringNew), R.drawable.keyring_edit_24,
                        () -> onAction(Action.REPLACE, current));
                buttonsView.setFilled(false, true);
                break;
            case ADD:
            case ADD_OFF:
                buttonsView.setPrimary(getString(R.string.OEKeyringAdd), R.drawable.keyring_add_24,
                        () -> onAction(Action.ADD, current));
                buttonsView.setSecondary(null, 0, null);
                buttonsView.setFilled(true, false);
                break;
        }
        boolean enabled = rows.buttons() != KeyringPageRows.Buttons.ADD_OFF;
        buttonsView.setEnabled(enabled, enabled);
    }

    void onAction(Action action, KeyringSnapshot.Account account) {
        if (getParentActivity() == null) {
            return;
        }
        switch (action) {
            case SHOW:
                KeyringShowDialog.show(this, account.account());
                break;
            case ADD:
                if (snapshot.warning() == KeyringWarning.NO_SCREEN_LOCK
                        || snapshot.warning() == KeyringWarning.LOCK_REMOVED) {
                    presentFragment(new KeyringProtectActivity(account.account(), this));
                } else {
                    KeyringPhraseSheet.add(this, account.account());
                }
                break;
            case PROTECT:
                presentFragment(new KeyringProtectActivity(account.account(), this));
                break;
            case REPLACE:
                KeyringPhraseSheet.replace(this, account.account());
                break;
            case OPEN_ACCOUNT:
                new KeyringAccountSheet(this, account, snapshot.paused(), picked -> onAction(picked, account)).open();
                break;
            case REMOVE:
                askToRemove(account.account());
                break;
            case CLEAR:
                askFirst(R.string.OEKeyringClear, getString(R.string.OEKeyringClearText), R.string.Clear,
                        () -> Keyring.get().clear(this, false, cleared -> {
                        }));
                break;
        }
    }

    private void askToRemove(int account) {
        String name = UserObject.getUserName(UserConfig.getInstance(account).getCurrentUser());
        askFirst(R.string.OEKeyringRemove, formatString(R.string.OEKeyringRemoveText, name), R.string.Remove,
                () -> Keyring.get().remove(this, account, removed -> {
                }));
    }

    /** An ordinary question with a red button. */
    private void askFirst(int title, CharSequence text, int button, Runnable then) {
        AlertDialog alert = new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(getString(title))
                .setMessage(text)
                .setPositiveButton(getString(button), (dialog, which) -> then.run())
                .setNegativeButton(getString(R.string.Cancel), null)
                .create();
        showDialog(alert);
        // Builder.makeRed only works for a dialog that the builder shows itself
        alert.makeRed(AlertDialog.BUTTON_POSITIVE);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        // The list asks once before there is anything to show
        if (rows == null) {
            return;
        }
        if (rows.warning() != KeyringWarning.NONE) {
            items.add(UItem.asCustom(warningView, LayoutHelper.WRAP_CONTENT));
            items.add(UItem.asShadow(GAP_WARNING, null));
        }
        items.add(UItem.asCustom(heroView, LayoutHelper.WRAP_CONTENT));
        if (rows.rejectedNote()) {
            items.add(UItem.asCustom(rejectedView, LayoutHelper.WRAP_CONTENT));
        }
        if (rows.modes()) {
            items.add(UItem.asCustom(modeView, LayoutHelper.WRAP_CONTENT));
        }
        items.add(UItem.asCustom(buttonsView, LayoutHelper.WRAP_CONTENT));
        if (rows.pitch()) {
            fillPitch(items);
        }
        if (rows.others()) {
            fillOthers(items);
        }
        if (rows.confirmation()) {
            items.add(UItem.asShadow(GAP_CONFIRMATION, null));
            items.add(UItem.asHeader(getString(R.string.OEKeyringConfirmation)));
            items.add(UItem.asCustom(confirmView, LayoutHelper.WRAP_CONTENT));
            items.add(UItem.asCustom(pluginsView, LayoutHelper.WRAP_CONTENT));
        }
        if (rows.pause() || rows.history()) {
            items.add(UItem.asShadow(GAP_HISTORY, null));
            if (rows.pause()) {
                items.add(ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asSwitch(ITEM_PAUSE, R.drawable.keyring_pause_24,
                        getString(R.string.OEKeyringPause), getString(R.string.OEKeyringPauseInfo), snapshot.paused())));
            }
            if (rows.history()) {
                String last = snapshot.lastEntryAt() > 0
                        ? formatString(R.string.OEKeyringLast, KeyringText.when(snapshot.lastEntryAt()))
                        : getString(R.string.OEKeyringNoEntries);
                items.add(ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asLink(ITEM_HISTORY, R.drawable.aether_history_24,
                        getString(R.string.OEKeyringHistory), last, null)));
            }
        }
        items.add(UItem.asShadow(GAP_COMING_SOON, null));
        items.add(UItem.asHeader(getString(R.string.OEOrbitComingSoon)));
        items.add(UItem.asCustom(comingSoonView, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asShadow(GAP_ABOUT, null));
        items.add(ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asLink(ITEM_ABOUT, R.drawable.aether_info_24,
                getString(R.string.OEKeyringAbout), getString(R.string.OEKeyringAboutInfo), null)));
    }

    private void fillPitch(ArrayList<UItem> items) {
        boolean master = snapshot.protection() == KeyringProtection.MASTER_PASSWORD;
        items.add(UItem.asShadow(GAP_PITCH, null));
        items.add(pitch(ITEM_PITCH_ENTERS, R.drawable.keyring_bot_24, R.string.OEKeyringPitch, R.string.OEKeyringPitchInfo));
        items.add(pitch(ITEM_PITCH_STAYS, R.drawable.aether_phone_24, R.string.OEKeyringStays, R.string.OEKeyringStaysInfo));
        items.add(pitch(ITEM_PITCH_OPENS, master ? R.drawable.keyring_password_24 : R.drawable.aether_lock_24,
                master ? R.string.OEKeyringByMaster : R.string.OEKeyringByLock, R.string.OEKeyringByInfo));
    }

    private static UItem pitch(int id, int icon, int title, int info) {
        return ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asValue(id, icon, getString(title), getString(info), null));
    }

    private void fillOthers(ArrayList<UItem> items) {
        items.add(UItem.asShadow(GAP_OTHERS, null));
        items.add(UItem.asHeader(getString(R.string.OEKeyringOthers)));
        for (KeyringSnapshot.Account account : snapshot.others()) {
            TLRPC.User user = UserConfig.getInstance(account.account()).getCurrentUser();
            String name = UserObject.getUserName(user);
            UItem item;
            if (account.saved()) {
                String state = getString(account.rejectedAt() > 0 ? R.string.OEKeyringRejected : R.string.OEKeyringSaved);
                item = ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asLink(ITEM_ACCOUNT, 0, name, state, modeName(account.mode())));
            } else {
                item = ServiceRowCell.Factory.asButton(ITEM_ACCOUNT, 0, name, getString(R.string.OEKeyringNoPhrase),
                        getString(R.string.OEKeyringAddShort), false);
                if (rows.buttons() == KeyringPageRows.Buttons.ADD_OFF) {
                    item = ServiceRowCell.Factory.waiting(item);
                }
            }
            items.add(ServiceRowCell.Factory.withAvatar(item, account.userId(), user));
        }
    }

    private static String modeName(KeyringMode mode) {
        return getString(mode == KeyringMode.AUTOMATIC ? R.string.OEKeyringAuto
                : mode == KeyringMode.ASK ? R.string.OEKeyringAsk : R.string.OEKeyringOff);
    }

    @Override
    protected void onItemClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ITEM_HISTORY) {
            presentFragment(new KeyringHistoryActivity());
        } else if (item.id == ITEM_ABOUT) {
            presentFragment(new KeyringAboutActivity());
        } else if (item.id == ITEM_PAUSE) {
            Keyring.get().setPaused(!snapshot.paused());
        } else if (item.id == ITEM_ACCOUNT) {
            onAccountClick(ServiceRowCell.Factory.userId(item), (ServiceRowCell) view, x);
        }
    }

    private void onAccountClick(long userId, ServiceRowCell cell, float x) {
        for (KeyringSnapshot.Account account : snapshot.others()) {
            if (account.userId() != userId) {
                continue;
            }
            if (account.saved()) {
                onAction(Action.OPEN_ACCOUNT, account);
            } else if (cell.isOnButton(x) && rows.buttons() != KeyringPageRows.Buttons.ADD_OFF) {
                onAction(Action.ADD, account);
            }
        }
    }

    /** A drag on the slider must not turn into a swipe between tabs or back. */
    private boolean isOnSlider(MotionEvent event) {
        if (confirmView == null || !confirmView.isAttachedToWindow() || event == null) {
            return false;
        }
        int[] location = new int[2];
        confirmView.getLocationOnScreen(location);
        return event.getRawY() >= location[1] && event.getRawY() < location[1] + confirmView.getHeight();
    }

    @Override
    public boolean canParentTabsSlide(MotionEvent event, boolean forward) {
        return !isOnSlider(event);
    }

    @Override
    public boolean isSwipeBackEnabled(MotionEvent event) {
        return !isOnSlider(event);
    }
}
