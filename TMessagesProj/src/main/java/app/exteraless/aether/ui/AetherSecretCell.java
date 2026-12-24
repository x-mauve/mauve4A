package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SlideChooseView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** How long a decrypted secret stays: a slider with a stop for every time the server offers. */
final class AetherSecretCell extends LinearLayout {

    private final Utilities.Callback<Long> onPick;
    private final TextView valueView;
    private final Slider slider;
    /** The stops of the slider, which stay as they are under a finger. */
    private List<Long> stops = new ArrayList<>();
    /** What the server said. */
    private List<Long> options = new ArrayList<>();
    private long value;
    /** Under the finger. */
    private int picked;
    private boolean changing;

    AetherSecretCell(Context context, Theme.ResourcesProvider resourcesProvider, Utilities.Callback<Long> onPick) {
        super(context);
        this.onPick = onPick;
        setOrientation(VERTICAL);
        TextView titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        titleView.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        titleView.setText(getString(R.string.OEAetherSecret));
        ThemeBind.textColor(titleView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        valueView = new TextView(context);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        valueView.setSingleLine(true);
        ThemeBind.textColor(valueView, Theme.key_windowBackgroundWhiteValueText, resourcesProvider);
        addView(AetherLimitCell.line(context, titleView, valueView), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 21, 14, 21, 0));
        slider = new Slider(context, resourcesProvider);
        // The labels of the slider have room of their own above them
        addView(slider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 74, 0, -6, 0, 0));
    }

    /** @param options at least two, with the value among them */
    void bind(List<Long> options, long value, boolean changing) {
        this.options = new ArrayList<>(options);
        this.value = value;
        this.changing = changing;
        if (slider.touched) {
            // The finger comes first. What it leaves is shown right after
            return;
        }
        stops = this.options;
        picked = options.indexOf(value);
        String[] labels = new String[options.size()];
        // Only the ends: there is no room for the others, and the value says which one is chosen
        Arrays.fill(labels, "");
        labels[0] = AetherText.duration(options.get(0));
        labels[labels.length - 1] = AetherText.duration(options.get(options.size() - 1));
        slider.setOptions(picked, labels);
        slider.setAlpha(changing ? 0.5f : 1f);
        valueView.setAlpha(changing ? 0.5f : 1f);
        valueView.setText(AetherText.duration(value));
    }

    private void onReleased(boolean canceled) {
        long chosen = stops.get(picked);
        // The old value stays until the server confirms the new one
        bind(options, value, changing);
        if (!canceled && chosen != value) {
            onPick.run(chosen);
        }
    }

    private final class Slider extends SlideChooseView implements SlideChooseView.Callback {

        boolean touched;
        private boolean canceled;

        Slider(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context, resourcesProvider);
            setCallback(this);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                touched = !changing;
            }
            if (!touched) {
                // Began while nothing could be changed, and stays without effect to its end
                return true;
            }
            canceled = event.getAction() == MotionEvent.ACTION_CANCEL;
            return super.onTouchEvent(event);
        }

        @Override
        public void onOptionSelected(int index) {
            picked = index;
            valueView.setText(AetherText.duration(stops.get(index)));
            if (!touched) {
                // A screen reader has no finger to lift
                onReleased(changing);
            }
        }

        @Override
        public void onTouchEnd() {
            touched = false;
            onReleased(canceled);
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setContentDescription(getString(R.string.OEAetherSecret) + ", " + valueView.getText());
        }
    }
}
