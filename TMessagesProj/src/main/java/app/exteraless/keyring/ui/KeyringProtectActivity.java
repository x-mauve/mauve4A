package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;

import app.exteraless.keyring.Keyring;
import app.exteraless.keyring.KeyringProtection;
import app.exteraless.privacy.DeviceLock;
import app.exteraless.services.ui.ServiceButtonsCell;
import app.exteraless.services.ui.ServiceListActivity;
import app.exteraless.services.ui.ServiceRowCell;

/** What is to open the phrases: the screen lock of the phone or a master password. */
public class KeyringProtectActivity extends ServiceListActivity {

    private static final int ITEM_SCREEN_LOCK = 1;
    private static final int ITEM_MASTER = 2;

    /** Whose phrase was to be added, and the page that asked. */
    private final int account;
    private final BaseFragment page;

    private View headerView;
    private View nextView;
    private ServiceButtonsCell button;
    private boolean master;
    private boolean left;

    KeyringProtectActivity(int account, BaseFragment page) {
        this.account = account;
        this.page = page;
    }

    @Override
    public void onResume() {
        super.onResume();
        Keyring.get().checkLock();
        // Not right away: a screen can't close while it is being resumed
        AndroidUtilities.runOnUIThread(this::leaveIfDone);
    }

    /** With a screen lock or a vault there is nothing left to choose. */
    private void leaveIfDone() {
        if (left || getParentActivity() == null) {
            return;
        }
        boolean locked = DeviceLock.isSet(getParentActivity());
        if (locked || Keyring.get().snapshot(currentAccount).protection() != KeyringProtection.NONE) {
            left = true;
            finishFragment();
            if (locked) {
                addPhrase(page, account);
            }
        }
    }

    static void addPhrase(BaseFragment page, int account) {
        if (UserConfig.getInstance(account).isClientActivated()) {
            KeyringPhraseSheet.add(page, account);
        }
    }

    static void openScreenLockSettings(Activity activity) {
        if (activity == null) {
            return;
        }
        try {
            activity.startActivity(new Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD));
        } catch (Exception e) {
            try {
                activity.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
            } catch (Exception e2) {
                FileLog.e(e2);
            }
        }
    }

    @Override
    protected CharSequence title() {
        return getString(R.string.OEKeyringProtect);
    }

    @Override
    protected void createViews(Context context) {
        headerView = KeyringViews.header(context, getResourceProvider(), R.drawable.aether_lock_24,
                getString(R.string.OEKeyringProtectTitle), getString(R.string.OEKeyringProtectText));

        LinearLayout next = new LinearLayout(context);
        next.setOrientation(LinearLayout.VERTICAL);
        button = new ServiceButtonsCell(context, getResourceProvider());
        next.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 6, 0, 6, 0));
        TextView note = new TextView(context);
        note.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14);
        note.setLineSpacing(dp(2), 1f);
        note.setGravity(Gravity.CENTER_HORIZONTAL);
        note.setText(getString(R.string.OEKeyringProtectNote));
        ThemeBind.textColor(note, Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider());
        next.addView(note, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 36, 0, 36, 0));
        nextView = next;
        updateButton();
    }

    private void updateButton() {
        button.setPrimary(getString(master ? R.string.OEKeyringContinue : R.string.OEKeyringAndroidSettings), 0, () -> {
            if (master) {
                presentFragment(new KeyringMasterActivity(account, page, this));
            } else {
                openScreenLockSettings(getParentActivity());
            }
        });
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asCustomShadow(headerView, LayoutHelper.WRAP_CONTENT));
        items.add(choice(ITEM_SCREEN_LOCK, R.drawable.aether_phone_24, R.string.OEKeyringScreenLock,
                R.string.OEKeyringScreenLockInfo, !master));
        items.add(choice(ITEM_MASTER, R.drawable.keyring_password_24, R.string.OEKeyringMaster,
                R.string.OEKeyringMasterInfo, master));
        items.add(UItem.asCustomShadow(nextView, LayoutHelper.WRAP_CONTENT));
    }

    private static UItem choice(int id, int icon, int title, int info, boolean chosen) {
        UItem item = ServiceRowCell.Factory.asRadio(id, getString(title), getString(info), chosen);
        item.iconResId = icon;
        return ServiceRowCell.Factory.roomy(item);
    }

    @Override
    protected void onItemClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ITEM_SCREEN_LOCK || item.id == ITEM_MASTER) {
            master = item.id == ITEM_MASTER;
            updateButton();
            update();
        }
    }
}
