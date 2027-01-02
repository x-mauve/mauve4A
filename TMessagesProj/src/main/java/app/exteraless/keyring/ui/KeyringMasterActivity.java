package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.core.view.WindowInsetsCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FlagSecureReason;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;
import java.util.Arrays;

import app.exteraless.keyring.Keyring;
import app.exteraless.privacy.DeviceLock;
import app.exteraless.services.ui.ServiceButtonsCell;
import app.exteraless.services.ui.ServiceListActivity;

/**
 * Makes a master password. The screen can't be captured while it is there, and it closes when the app goes away or
 * the phone is turned, so nothing typed waits in the background.
 */
public class KeyringMasterActivity extends ServiceListActivity {

    private static final int MIN_LENGTH = 8;

    private final int account;
    private final BaseFragment page;
    private final BaseFragment protect;

    private View headerView;
    private View fieldsView;
    private View recoveryView;
    private View warningView;
    private ServiceButtonsCell button;
    private KeyringSecretField first;
    private KeyringSecretField second;
    private FlagSecureReason secure;
    private KeyringAway away;
    private boolean saving;
    private boolean left;

    KeyringMasterActivity(int account, BaseFragment page, BaseFragment protect) {
        this.account = account;
        this.page = page;
        this.protect = protect;
    }

    @Override
    protected CharSequence title() {
        return getString(R.string.OEKeyringMaster);
    }

    @Override
    public View createView(Context context) {
        Window window = getParentActivity().getWindow();
        if (secure == null) {
            // Before the screen is on the display
            secure = new FlagSecureReason(window, () -> true, true);
            secure.attach();
            away = new KeyringAway(getParentActivity(), false, this::leave);
        }
        return super.createView(context);
    }

    @Override
    public void onResume() {
        super.onResume();
        AndroidUtilities.runOnUIThread(() -> {
            // A screen lock was set up meanwhile, and a master password is only for a phone without one
            if (!left && !saving && getParentActivity() != null && DeviceLock.isSet(getParentActivity())) {
                finishAndAdd();
            }
        });
    }

    @Override
    public void onFragmentDestroy() {
        left = true;
        wipe();
        if (away != null) {
            away.stop();
        }
        if (secure != null) {
            secure.detach();
        }
        super.onFragmentDestroy();
    }

    private void leave() {
        left = true;
        wipe();
        if (saving && protect != null) {
            // The vault is being made, and there will be nothing to choose
            protect.removeSelfFromStack();
        }
        removeSelfFromStack();
    }

    private void wipe() {
        if (first != null) {
            Arrays.fill(first.take(), '\0');
            Arrays.fill(second.take(), '\0');
            AndroidUtilities.hideKeyboard(first);
            AndroidUtilities.hideKeyboard(second);
        }
    }

    @Override
    protected void createViews(Context context) {
        wipe();
        headerView = KeyringViews.header(context, getResourceProvider(), R.drawable.keyring_password_24,
                getString(R.string.OEKeyringCreate), getString(R.string.OEKeyringCreateText));

        LinearLayout fields = new LinearLayout(context);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(18), dp(14), dp(18), dp(14));
        first = new KeyringSecretField(context, getString(R.string.OEKeyringMaster), getResourceProvider());
        first.setHint(getString(R.string.OEKeyringMinLength));
        second = new KeyringSecretField(context, getString(R.string.OEKeyringRepeat), getResourceProvider());
        fields.addView(first, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        fields.addView(second, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 18, 0, 0));
        fieldsView = fields;

        recoveryView = KeyringViews.inset(KeyringViews.note(context, getResourceProvider(), R.drawable.keyring_attention_24,
                getString(R.string.OEKeyringNoRecovery), Theme.key_windowBackgroundWhite, false));
        warningView = KeyringViews.inset(KeyringViews.note(context, getResourceProvider(), R.drawable.orbit_plugin_24,
                getString(R.string.OEKeyringMasterWarning), Theme.key_windowBackgroundWhite, true));

        button = new ServiceButtonsCell(context, getResourceProvider());
        button.setPrimary(getString(R.string.OEKeyringSavePassword), 0, this::save);
        first.setOnChange(this::updateButton);
        second.setOnChange(this::updateButton);
        second.setOnDone(this::save);
        updateButton();
    }

    static boolean isLongEnough(CharSequence password) {
        // Without a copy of the password. The vault counts once more, in the form it uses
        return Character.codePointCount(password, 0, password.length()) >= MIN_LENGTH;
    }

    /** A copy to wipe, the field keeps what it has. */
    static char[] copy(CharSequence text) {
        char[] copy = new char[text.length()];
        TextUtils.getChars(text, 0, copy.length, copy, 0);
        return copy;
    }

    private void updateButton() {
        boolean enabled = !saving && isLongEnough(first.text()) && isLongEnough(second.text());
        button.setEnabled(enabled, enabled);
    }

    private void save() {
        if (saving || left || !isLongEnough(first.text()) || !isLongEnough(second.text())) {
            return;
        }
        if (!TextUtils.equals(first.text(), second.text())) {
            second.setError(getString(R.string.OEKeyringMismatch));
            return;
        }
        if (DeviceLock.isSet(getParentActivity())) {
            finishAndAdd();
            return;
        }
        saving = true;
        updateButton();
        button.setLoading(true);
        AndroidUtilities.hideKeyboard(first);
        AndroidUtilities.hideKeyboard(second);
        Keyring.get().createMasterPassword(copy(first.text()), created -> {
            saving = false;
            if (left) {
                return;
            }
            button.setLoading(false);
            if (created) {
                finishAndAdd();
            } else {
                updateButton();
                BulletinFactory.of(this).createErrorBulletin(getString(R.string.ErrorOccurred), getResourceProvider()).show();
            }
        });
    }

    private void finishAndAdd() {
        left = true;
        wipe();
        if (protect != null) {
            protect.removeSelfFromStack();
        }
        finishFragment();
        KeyringProtectActivity.addPhrase(page, account);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asCustomShadow(headerView, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asCustom(fieldsView, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asCustomShadow(recoveryView, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asCustomShadow(warningView, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asCustomShadow(button, LayoutHelper.WRAP_CONTENT));
    }

    /** The end of the screen must not stay behind the keyboard. */
    @Override
    public WindowInsetsCompat onInsetsInternal(@NonNull View view, @NonNull WindowInsetsCompat windowInsets) {
        WindowInsetsCompat result = super.onInsetsInternal(view, windowInsets);
        mSystemInsets = AndroidUtilities.getDefaultWindowInsets(windowInsets, true);
        updateListPadding();
        return result;
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        return !saving && super.onBackPressed(invoked);
    }

    @Override
    public boolean isSwipeBackEnabled(MotionEvent event) {
        return !saving;
    }
}
