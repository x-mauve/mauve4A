package app.exteraless.general;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Path;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.EmojiTextView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SnowflakesEffect;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.MainTabsActivity;

import java.util.Calendar;

import app.exteraless.icons.IconShapeHelper;

/** Holiday greeting sheets shown over the dialogs list. */
public final class HolidaySheet extends BottomSheet {

    public enum Kind {
        WELCOME_06,
        CHRISTMAS,
        NEW_YEAR
    }

    private static final String PREF_PREFIX = "OEGeneralHolidaySheet_";
    private static final int WELCOME_YEAR = 2027;
    private static final int CHRISTMAS_YEAR = 2026;
    private static final int NEW_YEAR_EVENT_YEAR = 2027;

    /** One automatic attempt per activity launch. */
    private static boolean attemptedThisLaunch;

    private final BaseFragment fragment;

    /** Shows one sheet directly, for checking it by hand. */
    public static boolean show(BaseFragment fragment, Kind kind) {
        if (fragment == null || kind == null) {
            return false;
        }
        Activity activity = fragment.getParentActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return false;
        }
        return fragment.showDialog(new HolidaySheet(fragment, kind)) != null;
    }

    /** Resets the per-launch state when a new activity is created. */
    public static void resetLaunchState() {
        attemptedThisLaunch = false;
    }

    /** Applies the date windows, per-year preferences and one-sheet-per-launch rules. */
    public static void maybeShow(BaseFragment fragment) {
        if (attemptedThisLaunch || fragment == null || !app.exteraless.orbit.OrbitFeatures.isEnabled(app.exteraless.orbit.OrbitFeatures.HOLIDAYS)) {
            return;
        }
        attemptedThisLaunch = true;

        BaseFragment target = mainScreenFragment(fragment);
        if (target == null || !UserConfig.isValidAccount(UserConfig.selectedAccount)) {
            return;
        }
        Activity activity = target.getParentActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (hasOpenSheetOrDialog(fragment, target, activity)) {
            return;
        }

        long now = System.currentTimeMillis();
        SharedPreferences prefs = GeneralConfig.getPreferences();

        String welcomeKey = prefKey(Kind.WELCOME_06, WELCOME_YEAR);
        if (!prefs.getBoolean(welcomeKey, false)) {
            if (now < localTime(2027, Calendar.JANUARY, 15, 0, 0)) {
                showAndMark(target, Kind.WELCOME_06, prefs, welcomeKey);
                return;
            }
            // The welcome sheet expired while the user was away.
            prefs.edit().putBoolean(welcomeKey, true).apply();
        }

        String christmasKey = prefKey(Kind.CHRISTMAS, CHRISTMAS_YEAR);
        if (now >= localTime(2026, Calendar.DECEMBER, 25, 0, 0)
                && now < localTime(2026, Calendar.DECEMBER, 26, 0, 0)
                && !prefs.getBoolean(christmasKey, false)) {
            showAndMark(target, Kind.CHRISTMAS, prefs, christmasKey);
            return;
        }

        String newYearKey = prefKey(Kind.NEW_YEAR, NEW_YEAR_EVENT_YEAR);
        if (now >= localTime(2026, Calendar.DECEMBER, 31, 0, 0)
                && now < localTime(2027, Calendar.JANUARY, 2, 0, 0)
                && !prefs.getBoolean(newYearKey, false)) {
            showAndMark(target, Kind.NEW_YEAR, prefs, newYearKey);
        }
    }

    private static void showAndMark(BaseFragment target, Kind kind, SharedPreferences prefs, String key) {
        if (show(target, kind)) {
            prefs.edit().putBoolean(key, true).apply();
        }
    }

    private static String prefKey(Kind kind, int year) {
        return PREF_PREFIX + kind.name() + "_" + year;
    }

    private static long localTime(int year, int month, int day, int hour, int minute) {
        Calendar calendar = Calendar.getInstance();
        calendar.clear();
        calendar.set(year, month, day, hour, minute, 0);
        return calendar.getTimeInMillis();
    }

    private static BaseFragment mainScreenFragment(BaseFragment fragment) {
        BaseFragment current = fragment;
        if (current instanceof MainTabsActivity) {
            current = ((MainTabsActivity) current).getCurrentVisibleFragment();
        }
        if (current instanceof DialogsActivity) {
            DialogsActivity dialogs = (DialogsActivity) current;
            if (dialogs.isMainDialogList() && !dialogs.isArchive() && !dialogs.isCommunity()) {
                return current;
            }
        }
        return null;
    }

    private static boolean hasOpenSheetOrDialog(BaseFragment original, BaseFragment target, Activity activity) {
        if (original != null && (BaseFragment.hasSheets(original)
                || isDialogShowing(original.getVisibleDialog()))) {
            return true;
        }
        if (target != original && (BaseFragment.hasSheets(target)
                || isDialogShowing(target.getVisibleDialog()))) {
            return true;
        }
        if (activity instanceof LaunchActivity) {
            LaunchActivity launch = (LaunchActivity) activity;
            if (launch.isStartupOverlayShowing()) {
                return true;
            }
            if (isDialogShowing(launch.getVisibleDialog())) {
                return true;
            }
            for (Dialog dialog : launch.visibleDialogs) {
                if (isDialogShowing(dialog)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isDialogShowing(Dialog dialog) {
        return dialog != null && dialog.isShowing();
    }

    private HolidaySheet(BaseFragment fragment, Kind kind) {
        super(fragment.getParentActivity(), false, fragment.getResourceProvider());
        this.fragment = fragment;
        fixNavigationBar();

        Context context = getContext();
        int accent = getThemedColor(Theme.key_featuredStickers_addButton);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(8), dp(20), dp(16));

        View handle = new View(context);
        handle.setBackground(Theme.createRoundRectDrawable(dp(2),
                ColorUtils.setAlphaComponent(getThemedColor(Theme.key_dialogTextGray2), 0x66)));
        content.addView(handle, LayoutHelper.createLinear(32, 4, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 16));

        content.addView(createHeader(context), LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, 96, Gravity.CENTER_HORIZONTAL));

        EmojiTextView title = new EmojiTextView(context);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        title.setTypeface(AndroidUtilities.bold());
        title.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
        title.setGravity(Gravity.CENTER);
        title.setText(titleRes(kind));
        content.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT,
                LayoutHelper.WRAP_CONTENT, 0, 12, 0, 0));

        TextView body = new TextView(context);
        body.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        body.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
        body.setGravity(Gravity.CENTER);
        body.setLineSpacing(dp(3), 1f);
        body.setText(bodyText(kind));
        content.addView(body, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT,
                LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));

        TextView actionButton = new TextView(context);
        actionButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        actionButton.setTypeface(AndroidUtilities.bold());
        actionButton.setGravity(Gravity.CENTER);
        actionButton.setSingleLine(true);
        actionButton.setEllipsize(TextUtils.TruncateAt.END);
        actionButton.setPadding(dp(12), 0, dp(12), 0);
        actionButton.setTextColor(getThemedColor(Theme.key_featuredStickers_buttonText));
        actionButton.setText(getString(R.string.HolidayThanks));
        actionButton.setBackground(Theme.AdaptiveRipple.filledRect(accent, 24));
        actionButton.setOnClickListener(v -> dismiss());
        content.addView(actionButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 20, 0, 0));

        if (kind == Kind.WELCOME_06) {
            TextView channelButton = new TextView(context);
            channelButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            channelButton.setTypeface(AndroidUtilities.bold());
            channelButton.setTextColor(accent);
            channelButton.setGravity(Gravity.CENTER);
            channelButton.setSingleLine(true);
            channelButton.setEllipsize(TextUtils.TruncateAt.END);
            channelButton.setPadding(dp(12), 0, dp(12), 0);
            channelButton.setText(getString(R.string.HolidayOpenChannel));
            channelButton.setBackground(Theme.AdaptiveRipple.filledRect(
                    ColorUtils.setAlphaComponent(accent, 0x1F), 20));
            channelButton.setOnClickListener(v -> {
                dismiss();
                fragment.getMessagesController().openByUserName("mauveApp", fragment, 1);
            });
            content.addView(channelButton, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, 40, 0, 10, 0, 0));
        }

        setCustomView(content);
    }

    private View createHeader(Context context) {
        FrameLayout header = new FrameLayout(context);

        // Draw the snow first so it falls behind the icon.
        SnowView snow = new SnowView(context);
        header.addView(snow, LayoutHelper.createFrame(128, 96, Gravity.CENTER));

        ImageView logo = new ImageView(context) {
            private Path shape;

            @Override
            public void draw(Canvas canvas) {
                if (shape == null) {
                    shape = IconShapeHelper.getFinalIconShapePath(64, 64, 16);
                }
                canvas.save();
                canvas.clipPath(shape);
                super.draw(canvas);
                canvas.restore();
            }
        };
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setBackgroundResource(R.drawable.newyear_icon_background);
        logo.setImageResource(R.drawable.newyear_icon_foreground);
        header.addView(logo, LayoutHelper.createFrame(64, 64, Gravity.CENTER));
        return header;
    }

    private static final class SnowView extends View {
        private final SnowflakesEffect effect = new SnowflakesEffect(0);

        SnowView(Context context) {
            super(context);
            effect.setColorKey(Theme.key_dialogTextGray2);
            setWillNotDraw(false);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            effect.onDraw(this, canvas);
        }
    }

    private static int titleRes(Kind kind) {
        switch (kind) {
            case CHRISTMAS:
                return R.string.HolidayChristmasTitle;
            case NEW_YEAR:
                return R.string.HolidayNewYearTitle;
            case WELCOME_06:
            default:
                return R.string.HolidayWelcomeTitle;
        }
    }

    private static CharSequence bodyText(Kind kind) {
        switch (kind) {
            case CHRISTMAS:
                return getString(R.string.HolidayChristmasBody);
            case NEW_YEAR:
                return getString(R.string.HolidayNewYearBody);
            case WELCOME_06:
            default:
                return LocaleController.getString(R.string.HolidayWelcomeBody1)
                        + "\n\n"
                        + LocaleController.getString(R.string.HolidayWelcomeBody2);
        }
    }
}
