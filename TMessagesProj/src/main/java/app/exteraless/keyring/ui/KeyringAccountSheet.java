package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.PorterDuff;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import app.exteraless.appearance.AppearanceConfig;
import app.exteraless.keyring.Keyring;
import app.exteraless.keyring.KeyringSnapshot;

/** Settings of another account that has a phrase. Shows no secret. */
final class KeyringAccountSheet extends KeyringSheet {

    /** @param onAction gets SHOW, REPLACE or REMOVE, once the sheet is closing */
    KeyringAccountSheet(BaseFragment from, KeyringSnapshot.Account account, boolean paused,
                        Utilities.Callback<KeyringActivity.Action> onAction) {
        super(from, false);
        Context context = getContext();

        String info = getString(account.rejectedAt() > 0 ? R.string.OEKeyringRejected : R.string.OEKeyringSaved);
        if (account.lastEntryAt() > 0) {
            info += "\n" + formatString(R.string.OEKeyringLast, KeyringText.when(account.lastEntryAt()));
        }
        addAccount(account.account(), info);

        KeyringModePicker picker = new KeyringModePicker(context, resourcesProvider);
        picker.set(account.mode(), paused, false);
        picker.setOnPick(mode -> Keyring.get().setMode(account.userId(), mode));
        // The picker has sides of its own, and stands in line with the rest
        body.addView(picker, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, -18, 8, -18, 0));

        int outer = AppearanceConfig.sectionRadius();
        int inner = Math.min(4, outer);
        addRow(R.drawable.keyring_show_24, R.string.OEKeyringShow, false, outer, inner, 6,
                () -> choose(onAction, KeyringActivity.Action.SHOW));
        addRow(R.drawable.keyring_edit_24, R.string.OEKeyringReplaceTitle, false, inner, inner, 2,
                () -> choose(onAction, KeyringActivity.Action.REPLACE));
        addRow(R.drawable.keyring_remove_24, R.string.OEKeyringRemove, true, inner, outer, 2,
                () -> choose(onAction, KeyringActivity.Action.REMOVE));
    }

    private void choose(Utilities.Callback<KeyringActivity.Action> onAction, KeyringActivity.Action action) {
        if (!isClosed()) {
            close();
            onAction.run(action);
        }
    }

    private void addRow(int icon, int text, boolean red, int top, int bottom, int gap, Runnable onClick) {
        Context context = getContext();
        boolean rtl = LocaleController.isRTL;
        ImageView iconView = new ImageView(context);
        iconView.setScaleType(ImageView.ScaleType.CENTER);
        iconView.setImageResource(icon);
        iconView.setColorFilter(color(red ? Theme.key_text_RedRegular : Theme.key_windowBackgroundWhiteGrayIcon),
                PorterDuff.Mode.SRC_IN);
        TextView textView = text(16, red ? Theme.key_text_RedRegular : Theme.key_dialogTextBlack);
        textView.setText(getString(text));

        LinearLayout row = new LinearLayout(context) {
            @Override
            public CharSequence getAccessibilityClassName() {
                return "android.widget.Button";
            }
        };
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setPadding(dp(18), dp(12), dp(18), dp(12));
        row.setBackground(Theme.createRoundRectDrawable(dp(top), dp(bottom), color(Theme.key_windowBackgroundGray)));
        row.setForeground(Theme.createRadSelectorDrawable(color(Theme.key_listSelector), top, top, bottom, bottom));
        row.setFocusable(true);
        row.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams textParams = LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f,
                Gravity.NO_GRAVITY, rtl ? 0 : 18, 0, rtl ? 18 : 0, 0);
        if (rtl) {
            row.addView(textView, textParams);
            row.addView(iconView, LayoutHelper.createLinear(24, 24));
        } else {
            row.addView(iconView, LayoutHelper.createLinear(24, 24));
            row.addView(textView, textParams);
        }
        body.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, gap, 0, 0));
    }
}
