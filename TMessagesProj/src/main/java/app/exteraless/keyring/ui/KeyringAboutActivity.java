package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.app.KeyguardManager;
import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;

import app.exteraless.keyring.Keyring;
import app.exteraless.keyring.KeyringProtection;
import app.exteraless.services.ui.ServiceListActivity;
import app.exteraless.services.ui.ServiceRowCell;

/** What Keyring is and how it protects the phrases. */
public class KeyringAboutActivity extends ServiceListActivity implements NotificationCenter.NotificationCenterDelegate {

    private static final int ITEM_ONLY_HERE = 1;
    private static final int ITEM_ENCRYPTED = 2;
    private static final int ITEM_OPENS = 3;
    private static final int ITEM_CHANGE_PASSWORD = 4;
    private static final int ITEM_USE_LOCK = 5;
    private static final int ITEM_OPEN_PAGE = 6;
    private static final int ITEM_PLUGINS = 7;
    private static final int ITEM_IN_BOT = 8;

    private View headerView;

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
        // A screen lock may have been set up in Android settings meanwhile
        update();
    }

    @Override
    protected CharSequence title() {
        return getString(R.string.OEKeyringAbout);
    }

    @Override
    protected void createViews(Context context) {
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        header.setPadding(dp(12), dp(20), dp(12), dp(16));

        ImageView logo = new ImageView(context);
        logo.setImageResource(R.drawable.keyring_logo);
        header.addView(logo, LayoutHelper.createLinear(96, 96));

        TextView name = new TextView(context);
        name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24);
        name.setTypeface(AndroidUtilities.bold());
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        name.setText(getString(R.string.OEKeyringName));
        ThemeBind.textColor(name, Theme.key_windowBackgroundWhiteBlackText, getResourceProvider());
        header.addView(name, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 18, 0, 0));

        TextView text = new TextView(context);
        text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        text.setLineSpacing(dp(2), 1f);
        text.setGravity(Gravity.CENTER_HORIZONTAL);
        text.setMaxWidth(dp(340));
        text.setText(getString(R.string.OEKeyringAboutText));
        ThemeBind.textColor(text, Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider());
        header.addView(text, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL, 0, 6, 0, 0));
        headerView = header;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        boolean master = Keyring.get().snapshot(currentAccount).protection() == KeyringProtection.MASTER_PASSWORD;
        items.add(UItem.asCustomShadow(headerView, LayoutHelper.WRAP_CONTENT));

        items.add(UItem.asHeader(getString(R.string.OEKeyringProtection)));
        items.add(fact(ITEM_ONLY_HERE, R.drawable.aether_phone_24, R.string.OEKeyringOnlyHere, R.string.OEKeyringOnlyHereInfo));
        items.add(fact(ITEM_ENCRYPTED, R.drawable.keyring_shield_24, R.string.OEKeyringEncrypted, R.string.OEKeyringEncryptedInfo));
        items.add(fact(ITEM_OPENS, master ? R.drawable.keyring_password_24 : R.drawable.aether_lock_24,
                master ? R.string.OEKeyringByMaster : R.string.OEKeyringByLock, R.string.OEKeyringByInfo));

        if (master) {
            items.add(UItem.asShadow(ITEM_CHANGE_PASSWORD, null));
            items.add(ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asLink(ITEM_CHANGE_PASSWORD,
                    R.drawable.keyring_edit_24, getString(R.string.OEKeyringChange), null, null)));
            items.add(ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asLink(ITEM_USE_LOCK, R.drawable.aether_phone_24,
                    getString(R.string.OEKeyringUseLock), hasScreenLock() ? null : getString(R.string.OEKeyringUseLockInfo), null)));
        }

        items.add(UItem.asShadow(ITEM_OPEN_PAGE, null));
        items.add(UItem.asHeader(getString(R.string.OEKeyringGoodToKnow)));
        items.add(fact(ITEM_OPEN_PAGE, R.drawable.keyring_show_24, R.string.OEKeyringOpenPage, R.string.OEKeyringOpenPageInfo));
        items.add(fact(ITEM_PLUGINS, R.drawable.orbit_plugin_24,
                master ? R.string.OEKeyringAnyPluginMaster : R.string.OEKeyringAnyPlugin,
                master ? R.string.OEKeyringAnyPluginMasterInfo : R.string.OEKeyringAnyPluginInfo));
        items.add(fact(ITEM_IN_BOT, R.drawable.keyring_bot_24, R.string.OEKeyringInBot, R.string.OEKeyringInBotInfo));
    }

    @Override
    protected void onItemClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ITEM_CHANGE_PASSWORD) {
            KeyringChangeSheet.show(this);
        } else if (item.id == ITEM_USE_LOCK) {
            if (hasScreenLock()) {
                Keyring.get().useScreenLock(this, done -> {
                });
            } else {
                KeyringProtectActivity.openScreenLockSettings(getParentActivity());
            }
        }
    }

    private static UItem fact(int id, int icon, int title, int info) {
        return ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asValue(id, icon, getString(title), getString(info), null));
    }

    // Only whether there is one: the second line of the row is about setting it up
    private static boolean hasScreenLock() {
        KeyguardManager keyguard = (KeyguardManager) ApplicationLoader.applicationContext.getSystemService(Context.KEYGUARD_SERVICE);
        return keyguard != null && keyguard.isDeviceSecure();
    }
}
