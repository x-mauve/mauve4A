package app.exteraless.orbit.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.PorterDuff;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;

import java.util.HashSet;

import app.exteraless.services.ui.ServiceButtonsCell;

/** The copy in Orbit and the settings of this device side by side, each with a button that keeps it. */
public final class OrbitChoiceCell extends LinearLayout implements Theme.Colorable {

    private final Theme.ResourcesProvider resourcesProvider;
    private final Column cloud;
    private final Column local;

    public OrbitChoiceCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setPadding(dp(18), dp(14), dp(18), dp(14));
        setBaselineAligned(false);
        cloud = new Column(context, R.drawable.orbit_cloud_24, R.string.OEOrbitInCloud, R.string.OEOrbitUseCloud);
        local = new Column(context, R.drawable.orbit_phone_24, R.string.OEOrbitOnDevice, R.string.OEOrbitUseLocal);
        boolean rtl = LocaleController.isRTL;
        // Equally high, so both buttons end up on one level
        addView(rtl ? local : cloud, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f, 0, 0, ServiceButtonsCell.GAP, 0));
        addView(rtl ? cloud : local, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f));
        updateColors();
    }

    /**
     * @param device null when unknown
     * @param date   0 when unknown
     */
    public void setCloud(String device, long date) {
        cloud.set(device, date);
    }

    public void setLocal(String device, long date) {
        local.set(device, date);
    }

    public void setListeners(Runnable useCloud, Runnable useLocal) {
        cloud.button.setOnClickListener(v -> useCloud.run());
        local.button.setOnClickListener(v -> useLocal.run());
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        ServiceButtonsCell.setEnabled(cloud.button, enabled);
        ServiceButtonsCell.setEnabled(local.button, enabled);
    }

    @Override
    public void updateColors() {
        ServiceButtonsCell.setSoftColors(cloud.button, resourcesProvider);
        ServiceButtonsCell.setSoftColors(local.button, resourcesProvider);
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_featuredStickers_addButton);
        colors.add(Theme.key_windowBackgroundWhite);
    }

    private final class Column extends LinearLayout {

        private final TextView deviceView;
        private final TextView dateView;
        private final TextView button;

        /** @param action what the button says to a screen reader, which reads it apart from the column */
        Column(Context context, int icon, int title, int action) {
            super(context);
            setOrientation(VERTICAL);
            int side = LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT;

            ImageView iconView = new ImageView(context);
            iconView.setImageResource(icon);
            ThemeBind.colorFilter(iconView, Theme.key_featuredStickers_addButton, resourcesProvider, PorterDuff.Mode.SRC_IN);
            addView(iconView, LayoutHelper.createLinear(26, 26, side));

            TextView titleView = createText(context, 16, Theme.key_windowBackgroundWhiteBlackText);
            titleView.setTypeface(AndroidUtilities.bold());
            titleView.setText(getString(title));
            addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 2));
            deviceView = createText(context, 13, Theme.key_windowBackgroundWhiteGrayText2);
            addView(deviceView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            dateView = createText(context, 13, Theme.key_windowBackgroundWhiteGrayText2);
            addView(dateView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            addView(new View(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));
            button = ServiceButtonsCell.createButton(context);
            button.setText(getString(R.string.OEOrbitUseThis));
            button.setContentDescription(getString(action));
            addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, ServiceButtonsCell.HEIGHT, 0, 12, 0, 0));
        }

        private TextView createText(Context context, int size, int colorKey) {
            TextView view = new TextView(context);
            view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
            view.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
            ThemeBind.textColor(view, colorKey, resourcesProvider);
            return view;
        }

        void set(String device, long date) {
            setLine(deviceView, device);
            setLine(dateView, OrbitActivity.describeCopy(date, null));
        }

        private void setLine(TextView view, String text) {
            view.setText(text);
            view.setVisibility(TextUtils.isEmpty(text) ? GONE : VISIBLE);
        }
    }
}
