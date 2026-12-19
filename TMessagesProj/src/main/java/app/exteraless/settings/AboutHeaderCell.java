package app.exteraless.settings;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.text.TextUtils;
import android.graphics.Canvas;
import android.graphics.Path;
import android.view.HapticFeedbackConstants;
import android.util.TypedValue;
import android.view.Gravity;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import app.exteraless.icons.IconPacksConfig;
import app.exteraless.icons.IconShapeHelper;
import app.exteraless.general.GeneralConfig;
import app.exteraless.updater.GitHubUpdater;
import app.exteraless.updater.MauveVersion;
import app.exteraless.updater.UpdateButton;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SnowflakesEffect;

/**
 * About-шапка корневого экрана exteraless.
 * Порт HeaderSettingsCell из exteraGram 12.9.0: логотип 72dp,
 * название 20sp bold, версия 15sp bold с кодом сборки в скобках.
 *
 * Форма логотипа — маска лаунчера, а не жёсткий круг: на прошивке со сквирклом
 * или каплей иконка в настройках выглядит так же, как на рабочем столе
 *. Переключается долгим
 * нажатием по самому логотипу, отдельной строки нет и у exteraGram.
 */
public class AboutHeaderCell extends LinearLayout {

    /** Цвет подложки иконки приложения, как R.color.ic_background в exteraGram. */
    public static final int LOGO_BACKGROUND = 0xFF6C63FF;

    /** Путь формы логотипа. Считается один раз, сбрасывается при смене режима. */
    private Path shapePath;
    private final ImageView logo;
    private UpdateButton updateButton;
    private TextView versionView;
    private GitHubUpdater.StateListener stateListener;
    private int versionBottomMargin;

    private Path shapePath() {
        if (shapePath == null) {
            shapePath = IconShapeHelper.getFinalIconShapePath(72, 72, 18);
        }
        return shapePath;
    }

    public AboutHeaderCell(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);

        logo = new ImageView(context) {
            @Override
            public void draw(Canvas canvas) {
                canvas.save();
                canvas.clipPath(shapePath());
                super.draw(canvas);
                canvas.restore();
            }
        };
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setBackgroundColor(LOGO_BACKGROUND);
        logo.setImageResource(R.drawable.exteraless_icon);
        logo.setOnLongClickListener(v -> {
            IconPacksConfig.toggleSystemIconShape();
            IconShapeHelper.invalidate();
            shapePath = null;
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS,
                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            v.invalidate();
            return true;
        });
        addView(logo, LayoutHelper.createLinear(72, 72,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 40, 0, 0));

        TextView title = new TextView(context);
        title.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        title.setTypeface(AndroidUtilities.bold());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);

        TextView version = new TextView(context);
        version.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        version.setTypeface(AndroidUtilities.bold());
        version.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        version.setGravity(Gravity.CENTER);
        version.setLineSpacing(AndroidUtilities.dp(2), 1f);
        bindVersion(title, version);
        // The bottom margin belongs to whichever line ends the text block
        boolean legacy = version.getVisibility() == VISIBLE;
        versionView = legacy ? version : title;
        versionBottomMargin = 28;
        addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 50, 16, 50, legacy ? 0 : versionBottomMargin));
        addView(version, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 60, 2, 60, versionBottomMargin));

        // Pill under the version line; while it is visible the header's 28dp
        // bottom margin moves onto it, otherwise version keeps the margin
        updateButton = new UpdateButton(context);
        addView(updateButton, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 40,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 14, 0, 28));
    }

    /** Routed from OpenExteraSettingsActivity: the cell has no fragment reference. */
    public void setUpdateDelegate(UpdateButton.UpdateDelegate delegate) {
        updateButton.setUpdateDelegate(delegate);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        // The first callback restores the current state without animating it in
        final boolean[] attached = {false};
        stateListener = (state, release, done, total) -> {
            updateButton.setState(state, done, total, attached[0]);
            int margin = state != GitHubUpdater.STATE_NONE ? 0 : AndroidUtilities.dp(versionBottomMargin);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) versionView.getLayoutParams();
            if (lp.bottomMargin != margin) {
                lp.bottomMargin = margin;
                versionView.setLayoutParams(lp);
            }
        };
        GitHubUpdater.addListener(stateListener);
        attached[0] = true;
        GitHubUpdater.refreshQuietly();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (stateListener != null) {
            GitHubUpdater.removeListener(stateListener);
            stateListener = null;
        }
    }

    public void setOnLogoClickListener(OnClickListener listener) {
        logo.setOnClickListener(listener);
    }

    /**
     * Fills the title and version lines: one "Mauve 0.5" line by default, or the
     * "mauve" title over the raw version when the legacy render is on. Tapping the
     * visible version copies the raw string either way.
     */
    public static void bindVersion(TextView title, TextView version) {
        TextView tappable;
        if (GeneralConfig.legacyVersionRender()) {
            title.setText(LocaleController.getString(R.string.OpenExtera));
            version.setText(buildVersionString());
            version.setVisibility(VISIBLE);
            tappable = version;
        } else {
            title.setText(MauveVersion.displayName(BuildVars.MAUVE_VERSION_STRING));
            version.setVisibility(GONE);
            tappable = title;
        }
        tappable.setOnClickListener(v -> copyVersion(v.getContext()));
        tappable.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS,
                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            startSnowfall(v);
            Toast.makeText(v.getContext(), LocaleController.getString(R.string.AboutNewYearToast),
                    Toast.LENGTH_SHORT).show();
            return true;
        });
    }

    private static final long SNOWFALL_DURATION_MS = 4000;
    private static SnowfallOverlay activeSnowfall;

    private static void startSnowfall(View anchor) {
        View root = anchor.getRootView();
        if (!(root instanceof ViewGroup)) {
            return;
        }
        ViewGroup parent = (ViewGroup) root;
        if (activeSnowfall != null) {
            if (activeSnowfall.getParent() == parent) {
                activeSnowfall.extend();
                return;
            }
            activeSnowfall.dismiss();
        }
        SnowfallOverlay overlay = new SnowfallOverlay(anchor.getContext());
        activeSnowfall = overlay;
        parent.addView(overlay, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.extend();
    }

    private static final class SnowfallOverlay extends View {
        private final SnowflakesEffect effect = new SnowflakesEffect(0);
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Runnable removeRunnable = this::dismiss;
        private boolean dismissed;

        SnowfallOverlay(Context context) {
            super(context);
            setWillNotDraw(false);
        }

        void extend() {
            handler.removeCallbacks(removeRunnable);
            handler.postDelayed(removeRunnable, SNOWFALL_DURATION_MS);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (!dismissed) {
                effect.onDraw(this, canvas);
            }
        }

        void dismiss() {
            if (dismissed) {
                return;
            }
            dismissed = true;
            handler.removeCallbacks(removeRunnable);
            if (activeSnowfall == this) {
                activeSnowfall = null;
            }
            ViewGroup parent = getParent() instanceof ViewGroup ? (ViewGroup) getParent() : null;
            if (parent != null) {
                parent.removeView(this);
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            dismissed = true;
            handler.removeCallbacks(removeRunnable);
            if (activeSnowfall == this) {
                activeSnowfall = null;
            }
        }
    }

    public static void copyVersion(Context context) {
        String text = buildVersionString();
        AndroidUtilities.addToClipboard(text);
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show();
    }

    /** "0.1.0-preview.1 (10000)": the mauve version plus versionCode from PackageInfo. */
    public static String buildVersionString() {
        StringBuilder sb = new StringBuilder(BuildVars.MAUVE_VERSION_STRING);
        try {
            PackageInfo info = ApplicationLoader.applicationContext.getPackageManager()
                    .getPackageInfo(ApplicationLoader.applicationContext.getPackageName(), 0);
            if (info != null) {
                sb.append(" (").append(info.versionCode).append(")");
            }
        } catch (Exception ignore) {
        }
        if (!TextUtils.isEmpty(BuildVars.BUILD_COMMIT_ID)) {
            sb.append(" · ").append(BuildVars.BUILD_COMMIT_ID);
        }
        return sb.toString();
    }
}
