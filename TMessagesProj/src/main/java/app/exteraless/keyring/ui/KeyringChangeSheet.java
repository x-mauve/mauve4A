package app.exteraless.keyring.ui;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

import java.util.Arrays;

import app.exteraless.keyring.Keyring;
import app.exteraless.services.ui.ServiceButtonsCell;

/** Changes the master password. */
final class KeyringChangeSheet extends KeyringSheet {

    private final KeyringSecretField current;
    private final KeyringSecretField next;
    private final KeyringSecretField repeat;
    private final ServiceButtonsCell buttons;
    private boolean saving;

    static void show(BaseFragment from) {
        if (from.getParentActivity() != null) {
            new KeyringChangeSheet(from).open();
        }
    }

    private KeyringChangeSheet(BaseFragment from) {
        super(from, true);
        addTitle(getString(R.string.OEKeyringChangeTitle));
        current = addField(R.string.OEKeyringCurrentPassword, 2);
        next = addField(R.string.OEKeyringNewPassword, 18);
        next.setHint(getString(R.string.OEKeyringMinLength));
        repeat = addField(R.string.OEKeyringRepeatNew, 18);
        repeat.setOnDone(this::save);

        buttons = new ServiceButtonsCell(getContext(), resourcesProvider);
        buttons.setPrimary(getString(R.string.Cancel), 0, this::dismiss);
        buttons.setSecondary(getString(R.string.Save), 0, this::save);
        buttons.setFilled(false, true);
        footer.addView(buttons, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 6, 8, 6, 0));
        updateButtons();
    }

    private KeyringSecretField addField(int label, int top) {
        Context context = getContext();
        KeyringSecretField field = new KeyringSecretField(context, getString(label), resourcesProvider);
        field.setOnChange(this::updateButtons);
        body.addView(field, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, top, 0, 0));
        return field;
    }

    private boolean isFilled() {
        return buttons != null && current.text().length() > 0 && KeyringMasterActivity.isLongEnough(next.text())
                && KeyringMasterActivity.isLongEnough(repeat.text());
    }

    private void updateButtons() {
        if (buttons != null) {
            buttons.setEnabled(!saving, !saving && isFilled());
        }
    }

    private void save() {
        if (saving || isClosed() || !isFilled()) {
            return;
        }
        if (!TextUtils.equals(next.text(), repeat.text())) {
            repeat.setError(getString(R.string.OEKeyringMismatch));
            return;
        }
        saving = true;
        updateButtons();
        AndroidUtilities.hideKeyboard(current);
        AndroidUtilities.hideKeyboard(next);
        AndroidUtilities.hideKeyboard(repeat);
        Keyring.get().changeMasterPassword(KeyringMasterActivity.copy(current.text()),
                KeyringMasterActivity.copy(next.text()), result -> {
            saving = false;
            if (isClosed()) {
                return;
            }
            updateButtons();
            switch (result.kind()) {
                case DONE:
                    close();
                    BulletinFactory.of(from).createSuccessBulletin(getString(R.string.Done), resourcesProvider).show();
                    break;
                case WRONG:
                    current.setError(getString(R.string.OEKeyringWrong));
                    break;
                case WAIT:
                    current.setError(formatString(R.string.OEKeyringWait, KeyringPasswordDialog.waitTime(result.waitMillis())));
                    break;
                case FAILED:
                    current.setError(getString(R.string.ErrorOccurred));
                    break;
            }
        });
    }

    @Override
    boolean isBusy() {
        return saving;
    }

    @Override
    void onClose() {
        for (KeyringSecretField field : new KeyringSecretField[]{current, next, repeat}) {
            Arrays.fill(field.take(), '\0');
            AndroidUtilities.hideKeyboard(field);
        }
    }
}
