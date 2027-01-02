package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.DialogInterface;
import android.content.res.Configuration;
import android.view.Gravity;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.util.Arrays;

import app.exteraless.keyring.Keyring;
import app.exteraless.keyring.KeyringMode;
import app.exteraless.keyring.KeyringPhrase;
import app.exteraless.keyring.KeyringProtection;
import app.exteraless.services.ui.ServiceButtonsCell;

/** Takes the phrase of an account, a first one or one in place of the saved one. */
public final class KeyringPhraseSheet extends KeyringSheet implements NotificationCenter.NotificationCenterDelegate {

    private final int account;
    private final long userId;
    private final KeyringSecretField field;
    private final ServiceButtonsCell buttons;
    private AlertDialog discard;
    /** Null keeps the mode there is. */
    private KeyringMode mode;
    private boolean saving;
    private boolean hadVault;

    public static void add(BaseFragment from, int account) {
        if (from.getParentActivity() != null) {
            new KeyringPhraseSheet(from, account, false).open();
        }
    }

    public static void replace(BaseFragment from, int account) {
        if (from.getParentActivity() != null) {
            new KeyringPhraseSheet(from, account, true).open();
        }
    }

    private KeyringPhraseSheet(BaseFragment from, int account, boolean replace) {
        super(from, true);
        this.account = account;
        userId = UserConfig.getInstance(account).getClientUserId();
        Context context = getContext();

        addTitle(getString(replace ? R.string.OEKeyringReplaceTitle : R.string.OEKeyringAdd));
        addAccount(account, getString(account == from.getCurrentAccount() ? R.string.OEKeyringCurrentAccount
                : replace ? R.string.OEKeyringSaved : R.string.OEKeyringNoPhrase));
        if (replace) {
            body.addView(KeyringViews.note(context, resourcesProvider, R.drawable.aether_info_24,
                            getString(R.string.OEKeyringReplaceNote), Theme.key_dialogBackground, false),
                    LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 16, 0, 0));
        }

        field = new KeyringSecretField(context, getString(replace ? R.string.OEKeyringNew : R.string.OEKeyringField),
                resourcesProvider);
        field.setHint(getString(R.string.OEKeyringFieldHint));
        body.addView(field, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 18, 0, 0));

        if (!replace) {
            mode = KeyringMode.ASK;
            KeyringModePicker picker = new KeyringModePicker(context, resourcesProvider);
            picker.set(mode, false, false);
            picker.setOnPick(picked -> mode = picked);
            // The picker has sides of its own, and stands in line with the rest
            body.addView(picker, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, -18, 8, -18, 0));
        }

        buttons = new ServiceButtonsCell(context, resourcesProvider);
        buttons.setPrimary(getString(R.string.Cancel), 0, this::dismiss);
        buttons.setSecondary(getString(replace ? R.string.OEKeyringReplace : R.string.Save), 0, this::save);
        buttons.setFilled(false, true);
        footer.addView(buttons, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 6, 8, 6, 0));

        if (!replace) {
            TextView note = text(13, Theme.key_dialogTextGray3);
            note.setGravity(Gravity.CENTER_HORIZONTAL);
            note.setText(getString(R.string.OEKeyringAddNote));
            note.setPadding(dp(SIDE), 0, dp(SIDE), 0);
            // On a low screen it scrolls with the rest, so the buttons don't take all of it
            boolean low = context.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
            (low ? body : footer).addView(note, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        field.setOnChange(this::updateButtons);
        field.setOnDone(this::save);
        updateButtons();
        checkCleared();
    }

    @Override
    void open() {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.keyringDidChange);
        super.open();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        checkCleared();
    }

    /** Closes when Keyring is cleared under the sheet, as "Forgot password?" does: the page starts over. */
    private void checkCleared() {
        if (Keyring.get().snapshot(account).protection() != KeyringProtection.NONE) {
            hadVault = true;
        } else if (hadVault && !isClosed()) {
            close();
        }
    }

    private void updateButtons() {
        buttons.setEnabled(!saving, !saving && field.text().length() > 0);
    }

    private void save() {
        if (saving || isClosed() || field.text().length() == 0) {
            return;
        }
        if (UserConfig.getInstance(account).getClientUserId() != userId) {
            // Another account has taken the slot meanwhile
            close();
            return;
        }
        KeyringPhrase.Problem problem = KeyringPhrase.check(field.text());
        if (problem == KeyringPhrase.Problem.TOO_LONG) {
            field.setError(getString(R.string.OEKeyringTooLong));
            return;
        }
        if (problem == KeyringPhrase.Problem.EMPTY) {
            AndroidUtilities.shakeView(field);
            return;
        }
        saving = true;
        updateButtons();
        AndroidUtilities.hideKeyboard(field);
        Keyring.get().save(from, account, KeyringPhrase.of(field.text()), mode, saved -> {
            saving = false;
            if (isClosed()) {
                return;
            }
            if (saved) {
                close();
            } else {
                updateButtons();
            }
        });
    }

    @Override
    boolean isBusy() {
        return saving;
    }

    @Override
    boolean mayClose() {
        if (field.text().length() == 0) {
            return true;
        }
        askToDiscard();
        return false;
    }

    private void askToDiscard() {
        if (discard != null) {
            return;
        }
        discard = new AlertDialog.Builder(getContext(), resourcesProvider)
                .setTitle(getString(R.string.OEKeyringDiscard))
                .setMessage(getString(R.string.OEKeyringDiscardText))
                .setPositiveButton(getString(R.string.Discard), (dialog, which) -> close())
                .setNegativeButton(getString(R.string.OEKeyringKeep), null)
                .create();
        discard.setOnDismissListener(dialog -> discard = null);
        discard.show();
        // Before the dialog is shown there is no button to paint
        discard.makeRed(DialogInterface.BUTTON_POSITIVE);
    }

    @Override
    void onClose() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.keyringDidChange);
        if (discard != null) {
            discard.dismiss();
        }
        Arrays.fill(field.take(), '\0');
        AndroidUtilities.hideKeyboard(field);
    }
}
