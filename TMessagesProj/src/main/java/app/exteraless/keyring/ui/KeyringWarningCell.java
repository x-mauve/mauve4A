package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.PorterDuff;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.util.HashSet;

import app.exteraless.appearance.AppearanceConfig;
import app.exteraless.keyring.KeyringWarning;
import app.exteraless.services.ui.ServiceButtonsCell;

/** The card on top of the page about a missing screen lock. */
final class KeyringWarningCell extends LinearLayout implements Theme.Colorable {

    private final Theme.ResourcesProvider resourcesProvider;
    private final ImageView iconView;
    private final TextView titleView;
    private final TextView textView;
    private final TextView button;

    KeyringWarningCell(Context context, Theme.ResourcesProvider resourcesProvider, Runnable onProtect) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setOrientation(VERTICAL);
        setPadding(dp(18), dp(16), dp(18), dp(16));
        boolean rtl = LocaleController.isRTL;
        int side = rtl ? Gravity.RIGHT : Gravity.LEFT;

        iconView = new ImageView(context);
        iconView.setScaleType(ImageView.ScaleType.CENTER);
        iconView.setImageResource(R.drawable.aether_lock_24);
        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(VERTICAL);
        titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setGravity(side);
        texts.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        textView = new TextView(context);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        textView.setGravity(side);
        textView.setLineSpacing(dp(2), 1f);
        texts.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));

        LinearLayout row = new LinearLayout(context);
        LayoutParams iconParams = LayoutHelper.createLinear(24, 24);
        LayoutParams textsParams = LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f,
                Gravity.NO_GRAVITY, rtl ? 0 : 18, 0, rtl ? 18 : 0, 0);
        if (rtl) {
            row.addView(texts, textsParams);
            row.addView(iconView, iconParams);
        } else {
            row.addView(iconView, iconParams);
            row.addView(texts, textsParams);
        }
        addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        button = ServiceButtonsCell.createMainButton(context, resourcesProvider);
        button.setText(getString(R.string.OEKeyringProtect));
        button.setOnClickListener(v -> onProtect.run());
        addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, ServiceButtonsCell.HEIGHT, 0, 14, 0, 0));
        updateColors();
    }

    void set(KeyringWarning warning) {
        boolean again = warning == KeyringWarning.SAVE_AGAIN;
        titleView.setText(getString(again ? R.string.OEKeyringLost
                : warning == KeyringWarning.LOCK_REMOVED ? R.string.OEKeyringNoLock : R.string.OEKeyringNeverLock));
        textView.setText(getString(again ? R.string.OEKeyringLostText
                : warning == KeyringWarning.LOCK_REMOVED ? R.string.OEKeyringNoLockText : R.string.OEKeyringNeverLockText));
        // With a screen lock back there is nothing to set up
        button.setVisibility(again ? GONE : VISIBLE);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateColors();
    }

    @Override
    public void updateColors() {
        int card = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
        int accent = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider);
        int text = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        iconView.setColorFilter(accent, PorterDuff.Mode.SRC_IN);
        titleView.setTextColor(text);
        textView.setTextColor(text);
        setBackground(Theme.createRoundRectDrawable(dp(AppearanceConfig.sectionRadius()), KeyringColors.soft(card, accent)));
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_windowBackgroundWhite);
        colors.add(Theme.key_featuredStickers_addButton);
        colors.add(Theme.key_windowBackgroundWhiteBlackText);
    }
}
