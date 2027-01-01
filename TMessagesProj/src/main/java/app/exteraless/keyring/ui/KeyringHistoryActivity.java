package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import app.exteraless.accountswitcher.AccountSwitcher;
import app.exteraless.keyring.Keyring;
import app.exteraless.keyring.KeyringEntry;
import app.exteraless.services.ui.ServiceListActivity;
import app.exteraless.services.ui.ServiceRowCell;

/** Every attempt to enter a phrase, by day. */
public class KeyringHistoryActivity extends ServiceListActivity implements NotificationCenter.NotificationCenterDelegate {

    private static final int ITEM_CLEAR = 1;
    /** Ids of the entries follow the ones above. */
    private static final int ITEM_ENTRY = 2;

    private TextView noteView;
    private TextView emptyView;
    /** The titles of the days change at midnight. */
    private final Runnable newDay = () -> {
        update();
        scheduleNewDay();
    };

    @Override
    public boolean onFragmentCreate() {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.keyringDidChange);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.keyringDidChange);
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        update();
    }

    @Override
    public void onResume() {
        super.onResume();
        // The day or the clock format may have changed meanwhile
        update();
        scheduleNewDay();
    }

    @Override
    public void onPause() {
        super.onPause();
        AndroidUtilities.cancelRunOnUIThread(newDay);
    }

    private void scheduleNewDay() {
        AndroidUtilities.cancelRunOnUIThread(newDay);
        Calendar midnight = Calendar.getInstance();
        midnight.add(Calendar.DAY_OF_YEAR, 1);
        midnight.set(Calendar.HOUR_OF_DAY, 0);
        midnight.set(Calendar.MINUTE, 0);
        midnight.set(Calendar.SECOND, 1);
        AndroidUtilities.runOnUIThread(newDay, midnight.getTimeInMillis() - System.currentTimeMillis());
    }

    @Override
    protected CharSequence title() {
        return getString(R.string.OEKeyringHistory);
    }

    @Override
    public View createView(Context context) {
        super.createView(context);
        emptyView = createNote(context);
        ((FrameLayout) fragmentView).addView(emptyView,
                LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 36, 0, 36, 0));
        update();
        return fragmentView;
    }

    @Override
    protected void createViews(Context context) {
        noteView = createNote(context);
        noteView.setPadding(dp(24), dp(12), dp(24), 0);
    }

    private TextView createNote(Context context) {
        TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        view.setLineSpacing(dp(2), 1f);
        view.setGravity(Gravity.CENTER_HORIZONTAL);
        view.setText(getString(R.string.OEKeyringHistoryNote));
        ThemeBind.textColor(view, Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider());
        return view;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        Map<Long, TLRPC.User> users = visibleUsers();
        String day = null;
        for (KeyringEntry entry : Keyring.get().history()) {
            if (!users.containsKey(entry.userId())) {
                continue;
            }
            String title = KeyringText.day(entry.time());
            if (!title.equals(day)) {
                if (day != null) {
                    // Gaps without ids look the same to the list, see KeyringActivity
                    items.add(UItem.asShadow(ITEM_ENTRY + (int) entry.id(), null));
                }
                day = title;
                items.add(UItem.asHeader(day));
            }
            TLRPC.User user = users.get(entry.userId());
            items.add(ServiceRowCell.Factory.withAvatar(ServiceRowCell.Factory.asEvent(ITEM_ENTRY + (int) entry.id(),
                    UserObject.getUserName(user), getString(happened(entry)), KeyringText.clock(entry.time()),
                    entry.result() == KeyringEntry.Result.REJECTED), entry.userId(), user));
        }
        if (emptyView != null) {
            emptyView.setVisibility(day == null ? View.VISIBLE : View.GONE);
        }
        if (day == null) {
            return;
        }
        items.add(UItem.asCustomShadow(noteView, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asShadow(ITEM_CLEAR, null));
        items.add(ServiceRowCell.Factory.asDanger(ITEM_CLEAR, R.drawable.keyring_remove_24,
                getString(R.string.OEKeyringClearHistory), null));
    }

    /** The accounts whose entries may be shown: one that a passcode hides stays out of sight. */
    private Map<Long, TLRPC.User> visibleUsers() {
        List<Integer> accounts = new ArrayList<>(AccountSwitcher.visibleAccounts());
        accounts.add(currentAccount);
        Map<Long, TLRPC.User> users = new HashMap<>();
        for (int account : accounts) {
            UserConfig config = UserConfig.getInstance(account);
            users.put(config.getClientUserId(), config.getCurrentUser());
        }
        return users;
    }

    private static int happened(KeyringEntry entry) {
        switch (entry.result()) {
            case DECLINED:
                return R.string.OEKeyringEntryDeclined;
            case REJECTED:
                return R.string.OEKeyringEntryRejected;
            case SILENT:
                return R.string.OEKeyringEntrySilent;
            default:
                return entry.way() == KeyringEntry.Way.AUTOMATIC ? R.string.OEKeyringEntryAuto
                        : entry.way() == KeyringEntry.Way.ASKED ? R.string.OEKeyringEntryAsked : R.string.OEKeyringEntryPill;
        }
    }

    @Override
    protected void onItemClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ITEM_CLEAR) {
            askAndClear();
        }
    }

    private void askAndClear() {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog alert = new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(getString(R.string.OEKeyringClearHistory))
                .setMessage(getString(R.string.OEKeyringClearHistoryText))
                .setPositiveButton(getString(R.string.Clear), (dialog, which) -> Keyring.get().clearHistory())
                .setNegativeButton(getString(R.string.Cancel), null)
                .create();
        showDialog(alert);
        // Builder.makeRed only works for a dialog that the builder shows itself
        alert.makeRed(AlertDialog.BUTTON_POSITIVE);
    }
}
