package app.exteraless.orbit.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.LayoutHelper;

import app.exteraless.backup.CloudBackup;
import app.exteraless.orbit.Orbit;
import app.exteraless.services.ui.ServiceButtonsCell;

/** Asks about auto-save before the first account connects. Closing it any other way than with the button does nothing. */
public final class OrbitConnectSheet extends BottomSheet {

    /** @param onConnect gets the auto-save choice, or null when the backup is off and nothing was offered */
    public OrbitConnectSheet(BaseFragment fragment, Utilities.Callback<Boolean> onConnect) {
        super(fragment.getParentActivity(), false, fragment.getResourceProvider());
        fixNavigationBar();

        Context context = getContext();
        // Without a config nobody knows yet, so offer it
        boolean offerAutoSave = Orbit.config() == null || CloudBackup.isAvailable();
        int side = LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT;

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(20), 0, dp(16));

        TextView title = new TextView(context);
        ThemeBind.textColor(title, Theme.key_dialogTextBlack, resourcesProvider);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        title.setTypeface(AndroidUtilities.bold());
        title.setGravity(side);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setText(formatString(R.string.OEOrbitConnectAs,
                UserObject.getUserName(UserConfig.getInstance(fragment.getCurrentAccount()).getCurrentUser())));
        content.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 21, 0, 21, 0));

        TextView text = new TextView(context);
        ThemeBind.textColor(text, Theme.key_dialogTextGray3, resourcesProvider);
        text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        text.setGravity(side);
        text.setLineSpacing(dp(2), 1f);
        text.setText(getString(offerAutoSave ? R.string.OEOrbitSheetText : R.string.OEOrbitConnectText));
        content.addView(text, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 21, 8, 21, 0));

        TextCheckCell autoSave = offerAutoSave ? new TextCheckCell(context, 21, true, resourcesProvider) : null;
        if (autoSave != null) {
            autoSave.setTextAndValueAndCheck(getString(R.string.OEOrbitAutoSave), getString(R.string.OEOrbitAutoSaveInfo), true, false, false);
            autoSave.setBackground(Theme.getSelectorDrawable(false));
            autoSave.setOnClickListener(v -> autoSave.setChecked(!autoSave.isChecked()));
            content.addView(autoSave, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 0));
        }

        TextView button = ServiceButtonsCell.createMainButton(context, resourcesProvider);
        button.setText(getString(R.string.OEOrbitConnect));
        button.setOnClickListener(v -> {
            // The sheet slides away for a while, and a second tap must not connect twice
            v.setOnClickListener(null);
            dismiss();
            onConnect.run(autoSave != null ? autoSave.isChecked() : null);
        });
        content.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 16, 16, 16, 0));

        setCustomView(content);
    }
}
