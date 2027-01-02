package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Build;
import android.os.PersistableBundle;
import android.os.SystemClock;
import android.text.method.ScrollingMovementMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

import app.exteraless.keyring.Keyring;

/** Shows a saved phrase for a short while. Closes as soon as the app pauses or the phone is turned. */
final class KeyringShowDialog {

    private static final long SHOWN = 30_000;
    private static final int LINES = 6;

    private final BaseFragment from;
    private final Theme.ResourcesProvider resourcesProvider;
    private TextView phraseView;
    private TextView leftView;
    private Countdown countdown;
    private AlertDialog dialog;
    private KeyringAway away;
    private long deadline;
    private int seconds;
    private final Runnable tick = this::tick;

    static void show(BaseFragment from, int account) {
        CharSequence name = UserObject.getUserName(UserConfig.getInstance(account).getCurrentUser());
        Keyring.get().show(from, account, phrase -> {
            if (phrase == null) {
                return;
            }
            String text;
            try (phrase) {
                Activity activity = from.getParentActivity();
                // The person may have left while the phrase was being opened
                if (activity == null || activity.isFinishing() || ApplicationLoader.mainInterfacePaused) {
                    return;
                }
                text = phrase.toText();
            }
            new KeyringShowDialog(from).open(name, text);
        });
    }

    private KeyringShowDialog(BaseFragment from) {
        this.from = from;
        resourcesProvider = from.getResourceProvider();
    }

    private void open(CharSequence name, String phrase) {
        Activity activity = from.getParentActivity();
        dialog = new AlertDialog.Builder(activity, resourcesProvider)
                .setTitle(getString(R.string.OEKeyringField))
                .setSubtitle(name)
                .setView(createContent(activity, phrase))
                .setNegativeButton(getString(R.string.Copy), (d, which) -> copy())
                .setPositiveButton(getString(R.string.Close), null)
                .create();
        dialog.setOnDismissListener(d -> closed());
        KeyringWindows.secure(dialog.getWindow());
        away = new KeyringAway(activity, true, dialog::dismiss);
        deadline = SystemClock.elapsedRealtime() + SHOWN;
        tick();
        dialog.show();
    }

    private View createContent(Context context, String phrase) {
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(8), dp(24), 0);

        int background = color(Theme.key_dialogBackground);
        int accent = color(Theme.key_featuredStickers_addButton);

        phraseView = new TextView(context);
        phraseView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        phraseView.setTypeface(AndroidUtilities.bold());
        phraseView.setTextColor(color(Theme.key_dialogTextBlack));
        phraseView.setGravity(Gravity.CENTER_HORIZONTAL);
        phraseView.setPadding(dp(18), dp(18), dp(18), dp(18));
        phraseView.setBackground(Theme.createRoundRectDrawable(dp(16), KeyringColors.soft(background, accent)));
        phraseView.setMaxLines(LINES);
        phraseView.setMovementMethod(new ScrollingMovementMethod());
        phraseView.setSaveEnabled(false);
        phraseView.setText(phrase);
        content.addView(phraseView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        countdown = new Countdown(context, accent, KeyringColors.soft(background, accent));
        content.addView(countdown, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 6, 0, 16, 0, 0));

        leftView = new TextView(context);
        leftView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        leftView.setTextColor(color(Theme.key_dialogTextGray3));
        leftView.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        content.addView(leftView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));
        return content;
    }

    private void tick() {
        long left = deadline - SystemClock.elapsedRealtime();
        if (left <= 0) {
            dialog.dismiss();
            return;
        }
        int now = (int) ((left + 999) / 1000);
        if (now != seconds) {
            seconds = now;
            leftView.setText(LocaleController.formatPluralString("OEKeyringCloses", seconds));
        }
        countdown.set(left / (float) SHOWN);
        AndroidUtilities.runOnUIThread(tick, 100);
    }

    private void copy() {
        ClipboardManager clipboard = (ClipboardManager) ApplicationLoader.applicationContext
                .getSystemService(Context.CLIPBOARD_SERVICE);
        // Not AndroidUtilities.addToClipboard: the clip must say that it is a secret
        ClipData clip = ClipData.newPlainText("", phraseView.getText().toString());
        PersistableBundle extras = new PersistableBundle();
        extras.putBoolean(Build.VERSION.SDK_INT >= 33 ? ClipDescription.EXTRA_IS_SENSITIVE
                : "android.content.extra.IS_SENSITIVE", true);
        clip.getDescription().setExtras(extras);
        try {
            clipboard.setPrimaryClip(clip);
        } catch (Exception e) {
            return;
        }
        BulletinFactory.of(from).createCopyBulletin(getString(R.string.TextCopied), resourcesProvider).show();
    }

    private void closed() {
        away.stop();
        AndroidUtilities.cancelRunOnUIThread(tick);
        phraseView.setText("");
    }

    private int color(int key) {
        return Theme.getColor(key, resourcesProvider);
    }

    /** The bar that runs down: what is left and what is gone, with a gap between them. */
    private static final class Countdown extends View {

        private final Paint left = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gone = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float share = 1f;

        Countdown(Context context, int leftColor, int goneColor) {
            super(context);
            left.setColor(leftColor);
            gone.setColor(goneColor);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void set(float share) {
            this.share = share;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float width = getWidth();
            float height = getHeight();
            float radius = height / 2f;
            float end = width * share;
            if (LocaleController.isRTL) {
                canvas.scale(-1, 1, width / 2f, 0);
            }
            canvas.drawRoundRect(0, 0, end, height, radius, radius, left);
            if (end + dp(4) < width) {
                canvas.drawRoundRect(end + dp(4), 0, width, height, radius, radius, gone);
            }
        }
    }
}
