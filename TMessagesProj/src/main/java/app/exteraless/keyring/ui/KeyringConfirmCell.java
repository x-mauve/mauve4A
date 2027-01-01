package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SlideChooseView;

import java.util.HashSet;

import app.exteraless.keyring.KeyringConfirm;

/** How long one confirmation lasts, on a slider with a stop for every choice. */
final class KeyringConfirmCell extends LinearLayout implements Theme.Colorable {

    private static final int[] NAMES = {
            R.string.OEKeyringEveryTime, R.string.OEKeyringMinute, R.string.OEKeyring5Minutes,
            R.string.OEKeyring15Minutes, R.string.OEKeyringHour, R.string.OEKeyringRestart
    };

    private final Theme.ResourcesProvider resourcesProvider;
    private final TextView titleView;
    private final TextView valueView;
    private final SlideChooseView slider;
    private final TextView startView;
    private final TextView endView;
    private KeyringConfirm confirm;
    private boolean touching;
    private Utilities.Callback<KeyringConfirm> onChange;

    KeyringConfirmCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setOrientation(VERTICAL);
        setPadding(0, dp(14), 0, dp(12));
        boolean rtl = LocaleController.isRTL;

        titleView = createText(context, 16);
        titleView.setText(getString(R.string.OEKeyringConfirm));
        valueView = createText(context, 16);
        LinearLayout header = new LinearLayout(context);
        header.setBaselineAligned(true);
        TextView first = rtl ? valueView : titleView;
        TextView second = rtl ? titleView : valueView;
        header.addView(first, first == titleView
                ? LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f)
                : LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        header.addView(second, second == titleView
                ? LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.NO_GRAVITY, 12, 0, 0, 0)
                : LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 12, 0, 0, 0));
        titleView.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
        addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 18, 0, 18, 0));

        slider = new SlideChooseView(context, resourcesProvider) {
            @Override
            public boolean onTouchEvent(MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    touching = true;
                }
                return super.onTouchEvent(event);
            }
        };
        slider.setBare();
        // The slider has no texts of its own here, so mirroring it is all that right-to-left needs
        slider.setScaleX(rtl ? -1 : 1);
        slider.setCallback(new SlideChooseView.Callback() {
            @Override
            public void onOptionSelected(int index) {
                showName(index);
                // A screen reader moves the slider without touching it
                if (!touching) {
                    report();
                }
            }

            @Override
            public void onTouchEnd() {
                touching = false;
                report();
            }
        });
        addView(slider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44, 0, 4, 0, 0));

        LinearLayout ends = new LinearLayout(context);
        startView = createText(context, 13);
        startView.setText(getString(NAMES[0]));
        endView = createText(context, 13);
        endView.setText(getString(NAMES[NAMES.length - 1]));
        startView.setGravity(Gravity.LEFT);
        endView.setGravity(Gravity.RIGHT);
        // The slider says the value itself
        for (View view : new View[]{startView, endView, valueView}) {
            view.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        ends.setLayoutDirection(LAYOUT_DIRECTION_LTR);
        ends.addView(rtl ? endView : startView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        ends.addView(rtl ? startView : endView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        if (rtl) {
            endView.setGravity(Gravity.LEFT);
            startView.setGravity(Gravity.RIGHT);
        }
        addView(ends, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 18, 0, 18, 0));
        updateColors();
    }

    private static TextView createText(Context context, int size) {
        TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        return view;
    }

    /** @param onChange told when the finger is up, so that a drag writes the choice once */
    void setOnChange(Utilities.Callback<KeyringConfirm> onChange) {
        this.onChange = onChange;
    }

    void set(KeyringConfirm confirm) {
        // A news about something else must not pull the handle out of the finger
        if (touching) {
            return;
        }
        this.confirm = confirm;
        String[] names = new String[NAMES.length];
        for (int i = 0; i < NAMES.length; i++) {
            names[i] = getString(NAMES[i]);
        }
        slider.setOptions(confirm.ordinal(), names);
        showName(confirm.ordinal());
    }

    private void showName(int index) {
        valueView.setText(getString(NAMES[index]));
    }

    private void report() {
        KeyringConfirm chosen = KeyringConfirm.values()[slider.getSelectedIndex()];
        if (chosen != confirm) {
            confirm = chosen;
            if (onChange != null) {
                onChange.run(chosen);
            }
        }
    }

    @Override
    public void updateColors() {
        int muted = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
        valueView.setTextColor(Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider));
        startView.setTextColor(muted);
        endView.setTextColor(muted);
        slider.invalidate();
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_windowBackgroundWhiteBlackText);
        colors.add(Theme.key_windowBackgroundWhiteGrayText2);
        colors.add(Theme.key_featuredStickers_addButton);
        colors.add(Theme.key_switchTrack);
        colors.add(Theme.key_switchTrackChecked);
        colors.add(Theme.key_windowBackgroundWhite);
    }
}
