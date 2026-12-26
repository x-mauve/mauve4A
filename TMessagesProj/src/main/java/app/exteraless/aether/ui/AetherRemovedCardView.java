package app.exteraless.aether.ui;

import static org.telegram.messenger.LocaleController.formatPluralString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.TextViewCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;

import app.exteraless.services.ui.ServiceButtonsCell;

/** How many messages are removed, with a button that brings all of them back. */
final class AetherRemovedCardView extends LinearLayout {

    /** In line with the rows. */
    private static final int SIDE = 21;

    private final TextView numberView;
    private final TextView textView;

    AetherRemovedCardView(Context context, Theme.ResourcesProvider resourcesProvider, Runnable onRestoreAll) {
        super(context);
        setOrientation(VERTICAL);
        int side = LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT;

        numberView = new TextView(context);
        numberView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 40);
        numberView.setTypeface(AndroidUtilities.bold());
        numberView.setIncludeFontPadding(false);
        numberView.setGravity(side);
        ThemeBind.textColor(numberView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        // Read together with the text
        numberView.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(numberView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, SIDE, 20, SIDE, 0));

        textView = new TextView(context);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        TextViewCompat.setLineHeight(textView, AndroidUtilities.dp(21));
        textView.setGravity(side);
        ThemeBind.textColor(textView, Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
        addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, SIDE, 4, SIDE, 0));

        TextView button = ServiceButtonsCell.createMainButton(context, resourcesProvider);
        button.setText(getString(R.string.OEAetherRestoreAll));
        button.setOnClickListener(v -> onRestoreAll.run());
        addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, ServiceButtonsCell.HEIGHT, SIDE, 16, SIDE, 18));
    }

    void bind(int total) {
        String number = AetherText.number(total);
        String text = formatPluralString("OEAetherRemovedText", total);
        numberView.setText(number);
        textView.setText(text);
        textView.setContentDescription(number + " " + text);
    }
}
