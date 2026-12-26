package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;

/** "Aether connected" under a session in Devices. */
public final class AetherConnectedLabel {

    /** In dp, like the rest. */
    public static final int HEIGHT = 24;

    private static final int ICON = 14;
    private static final float ACCENT = 0.12f;

    private AetherConnectedLabel() {
    }

    public static TextView create(Context context) {
        TextView label = new TextView(context);
        label.setText(LocaleController.getString(R.string.OEAetherSessionConnected));
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        label.setTypeface(AndroidUtilities.bold());
        label.setGravity(Gravity.CENTER_VERTICAL);
        label.setMaxLines(1);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setIncludeFontPadding(false);
        ThemeBind.textColor(label, Theme.key_featuredStickers_addButton);

        Drawable icon = ContextCompat.getDrawable(context, R.drawable.tabs_aether_active_24).mutate();
        icon.setBounds(0, 0, dp(ICON), dp(ICON));
        ThemeBind.drawableColorFilter(label, icon, Theme.key_featuredStickers_addButton, PorterDuff.Mode.SRC_IN);
        boolean rtl = LocaleController.isRTL;
        label.setCompoundDrawables(rtl ? null : icon, null, rtl ? icon : null, null);
        label.setCompoundDrawablePadding(dp(6));
        label.setPadding(dp(rtl ? 10 : 7), 0, dp(rtl ? 7 : 10), 0);

        int color = ColorUtils.blendARGB(Theme.getColor(Theme.key_windowBackgroundWhite), Theme.getColor(Theme.key_featuredStickers_addButton), ACCENT);
        ThemeBind.fillBackground(label, Theme.createRoundRectDrawable(dp(ExteraConfig.getPillRadius(HEIGHT / 2f)), color),
                ThemeBind.blend(Theme.key_windowBackgroundWhite, Theme.key_featuredStickers_addButton, ACCENT));
        return label;
    }
}
