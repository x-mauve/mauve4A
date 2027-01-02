package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.Configuration;
import android.graphics.PorterDuff;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.util.Arrays;

import app.exteraless.keyring.KeyringPasswordResult;

/**
 * Asks for the master password. UI thread only. Closes when the app goes away or the phone is turned, as the
 * prompt of the screen lock does, so what was typed doesn't wait in the background.
 */
public final class KeyringPasswordDialog implements Application.ActivityLifecycleCallbacks, ComponentCallbacks {

    /** Runs in the background, takes the array. DONE closes the dialog. */
    public interface Check {
        KeyringPasswordResult run(char[] password);
    }

    private final Activity activity;
    private final int orientation;
    private final Theme.ResourcesProvider resourcesProvider;
    private final Check check;
    private final Runnable onForgot;
    private final Utilities.Callback<Boolean> onClosed;

    private AlertDialog dialog;
    private AlertDialog forgotDialog;
    private View openButton;
    private KeyringSecretField field;
    private LinearLayout waitView;
    private TextView waitText;
    private Browser.Progress progress;
    private long waitUntil;
    private boolean checking;
    private boolean confirmed;
    private boolean closed;
    private final Runnable tick = this::showWait;

    /**
     * @param what       what the password is for, the line under the title
     * @param waitMillis how long there is no next try, 0 for a try right now
     * @param onForgot   the person chose to clear Keyring. Comes after onClosed
     * @param onClosed   exactly once, also when the dialog can't be shown. True only after a right password:
     *                   one that turns out right after Cancel doesn't count
     */
    public static void show(BaseFragment from, CharSequence what, long waitMillis, Check check,
                            Runnable onForgot, Utilities.Callback<Boolean> onClosed) {
        Activity activity = from == null ? null : from.getParentActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            onClosed.run(false);
            return;
        }
        KeyringPasswordDialog dialog = new KeyringPasswordDialog(activity, from.getResourceProvider(), check, onForgot, onClosed);
        try {
            dialog.open(what, waitMillis);
        } catch (Exception e) {
            FileLog.e("keyring: can't ask for the password: " + e.getClass().getName());
            dialog.close();
        }
    }

    private KeyringPasswordDialog(Activity activity, Theme.ResourcesProvider resourcesProvider, Check check,
                                  Runnable onForgot, Utilities.Callback<Boolean> onClosed) {
        this.activity = activity;
        orientation = activity.getResources().getConfiguration().orientation;
        this.resourcesProvider = resourcesProvider;
        this.check = check;
        this.onForgot = onForgot;
        this.onClosed = onClosed;
    }

    private void open(CharSequence what, long waitMillis) {
        dialog = new AlertDialog.Builder(activity, resourcesProvider)
                .setTitle(getString(R.string.OEKeyringMaster))
                .setSubtitle(what)
                .setView(createContent(activity))
                .setPositiveButton(getString(R.string.Open), (d, which) -> tryPassword())
                .setNegativeButton(getString(R.string.Cancel), (d, which) -> close())
                .create();
        dialog.setDismissDialogByButtons(false);
        // A tap past the dialog would throw away what was typed
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(d -> closed());
        KeyringWindows.secure(dialog.getWindow());
        activity.getApplication().registerActivityLifecycleCallbacks(this);
        activity.getApplication().registerComponentCallbacks(this);
        dialog.show();
        openButton = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        updateOpen();
        if (waitMillis > 0) {
            startWait(waitMillis);
        } else {
            field.focus();
        }
    }

    private View createContent(Context context) {
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(8), dp(24), 0);
        content.setClipToPadding(false);
        boolean rtl = LocaleController.isRTL;

        field = new KeyringSecretField(context, getString(R.string.OEKeyringPassword), resourcesProvider);
        field.setOnChange(this::updateOpen);
        field.setOnDone(this::tryPassword);
        content.addView(field, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        int red = color(Theme.key_text_RedRegular);
        ImageView icon = new ImageView(context);
        icon.setScaleType(ImageView.ScaleType.CENTER);
        icon.setImageResource(R.drawable.aether_history_24);
        icon.setColorFilter(red, PorterDuff.Mode.SRC_IN);
        waitText = new TextView(context);
        waitText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        waitText.setTextColor(color(Theme.key_dialogTextBlack));
        waitText.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
        waitView = new LinearLayout(context);
        waitView.setPadding(dp(16), dp(14), dp(16), dp(14));
        waitView.setBackground(Theme.createRoundRectDrawable(dp(16),
                KeyringColors.redSoft(color(Theme.key_dialogBackground), red)));
        LinearLayout.LayoutParams textParams = LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f,
                Gravity.NO_GRAVITY, rtl ? 0 : 14, 0, rtl ? 14 : 0, 0);
        if (rtl) {
            waitView.addView(waitText, textParams);
            waitView.addView(icon, LayoutHelper.createLinear(24, 24));
        } else {
            waitView.addView(icon, LayoutHelper.createLinear(24, 24));
            waitView.addView(waitText, textParams);
        }
        waitView.setVisibility(View.GONE);
        content.addView(waitView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextView forgotView = new TextView(context);
        forgotView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        forgotView.setTypeface(AndroidUtilities.bold());
        forgotView.setTextColor(color(Theme.key_featuredStickers_addButton));
        forgotView.setGravity(Gravity.CENTER_VERTICAL);
        forgotView.setText(getString(R.string.OEKeyringForgot));
        forgotView.setOnClickListener(v -> askToClear());
        content.addView(forgotView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 44,
                rtl ? Gravity.RIGHT : Gravity.LEFT, 0, 4, 0, 0));
        return content;
    }

    private void updateOpen() {
        if (openButton != null && !checking) {
            openButton.setEnabled(field.text().length() > 0);
        }
    }

    private void tryPassword() {
        if (checking || closed || waitUntil != 0 || field.text().length() == 0) {
            return;
        }
        checking = true;
        char[] password = field.take();
        field.setEnabled(false);
        // It starts only once, so each try needs its own
        progress = dialog.makeButtonLoading(DialogInterface.BUTTON_POSITIVE, false, false);
        progress.init();
        new Thread(() -> {
            KeyringPasswordResult result;
            try {
                result = check.run(password);
            } catch (Exception e) {
                FileLog.e("keyring: can't check the password: " + e.getClass().getName());
                result = new KeyringPasswordResult(KeyringPasswordResult.Kind.FAILED, 0);
            } finally {
                Arrays.fill(password, '\0');
            }
            KeyringPasswordResult finalResult = result;
            AndroidUtilities.runOnUIThread(() -> checked(finalResult));
        }, "keyring password").start();
    }

    private void checked(KeyringPasswordResult result) {
        checking = false;
        if (closed) {
            return;
        }
        progress.end();
        field.setEnabled(true);
        updateOpen();
        switch (result.kind()) {
            case DONE:
                confirmed = true;
                close();
                break;
            case WRONG:
                field.setError(getString(R.string.OEKeyringWrong));
                field.focus();
                break;
            case WAIT:
                startWait(result.waitMillis());
                break;
            case FAILED:
                // Not "wrong": the password may be right
                field.setError(getString(R.string.ErrorOccurred));
                field.focus();
                break;
        }
    }

    private void startWait(long millis) {
        waitUntil = SystemClock.elapsedRealtime() + millis;
        AndroidUtilities.hideKeyboard(field);
        field.setVisibility(View.GONE);
        waitView.setVisibility(View.VISIBLE);
        setOpenShown(false);
        showWait();
        waitText.announceForAccessibility(waitText.getText());
    }

    private void showWait() {
        if (closed) {
            return;
        }
        long left = waitUntil - SystemClock.elapsedRealtime();
        if (left <= 0) {
            waitUntil = 0;
            waitView.setVisibility(View.GONE);
            field.setVisibility(View.VISIBLE);
            setOpenShown(true);
            updateOpen();
            field.focus();
            return;
        }
        int seconds = (int) ((left + 999) / 1000);
        waitText.setText(formatString(R.string.OEKeyringWait, waitTime(left)));
        AndroidUtilities.runOnUIThread(tick, left - (seconds - 1) * 1000L);
    }

    /** How long there is no next try, as a text. */
    static String waitTime(long millis) {
        int seconds = (int) ((millis + 999) / 1000);
        return seconds <= 60 ? LocaleController.formatPluralString("Seconds", seconds)
                : AndroidUtilities.formatShortDuration(seconds);
    }

    /** Hiding alone isn't enough: the row of buttons still leaves a place for it. */
    private void setOpenShown(boolean shown) {
        ViewGroup buttons = dialog.getButtonsLayout();
        if (openButton == null || buttons == null || shown == (openButton.getParent() != null)) {
            return;
        }
        if (shown) {
            buttons.addView(openButton, 0);
        } else {
            buttons.removeView(openButton);
        }
    }

    private void askToClear() {
        if (closed || checking || forgotDialog != null) {
            return;
        }
        forgotDialog = new AlertDialog.Builder(activity, resourcesProvider)
                .setTitle(getString(R.string.OEKeyringForgotTitle))
                .setMessage(getString(R.string.OEKeyringForgotText))
                .setPositiveButton(getString(R.string.OEKeyringClear), (d, which) -> {
                    if (!closed) {
                        close();
                        onForgot.run();
                    }
                })
                .setNegativeButton(getString(R.string.Cancel), null)
                .create();
        forgotDialog.setOnDismissListener(d -> forgotDialog = null);
        forgotDialog.show();
        // Before the dialog is shown there is no button to paint
        forgotDialog.makeRed(DialogInterface.BUTTON_POSITIVE);
    }

    private void close() {
        if (dialog != null) {
            dialog.dismiss();
        }
        // A dialog that was never shown says nothing when it is dismissed
        closed();
    }

    private void closed() {
        if (closed) {
            return;
        }
        closed = true;
        AndroidUtilities.cancelRunOnUIThread(tick);
        activity.getApplication().unregisterActivityLifecycleCallbacks(this);
        activity.getApplication().unregisterComponentCallbacks(this);
        if (forgotDialog != null) {
            forgotDialog.dismiss();
        }
        if (field != null) {
            Arrays.fill(field.take(), '\0');
            AndroidUtilities.hideKeyboard(field);
        }
        onClosed.run(confirmed);
    }

    private int color(int key) {
        return Theme.getColor(key, resourcesProvider);
    }

    @Override
    public void onActivityDestroyed(@NonNull Activity destroyed) {
        if (destroyed == activity) {
            close();
        }
    }

    @Override
    public void onActivityCreated(@NonNull Activity activity, Bundle state) {
    }

    @Override
    public void onActivityStarted(@NonNull Activity activity) {
    }

    @Override
    public void onActivityResumed(@NonNull Activity activity) {
    }

    @Override
    public void onActivityPaused(@NonNull Activity activity) {
    }

    @Override
    public void onActivityStopped(@NonNull Activity stopped) {
        if (stopped == activity) {
            close();
        }
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration configuration) {
        if (configuration.orientation != orientation) {
            close();
        }
    }

    @Override
    public void onLowMemory() {
    }

    @Override
    public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle state) {
    }
}
