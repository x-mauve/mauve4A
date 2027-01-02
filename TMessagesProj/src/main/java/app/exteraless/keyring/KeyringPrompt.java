package app.exteraless.keyring;

import android.app.Activity;
import android.app.Application;
import android.app.KeyguardManager;
import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.hardware.biometrics.BiometricManager.Authenticators;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;

/**
 * Asks for the screen lock. One at a time, UI thread only. Unlike {@code DeviceLock} there is no way around:
 * whatever goes wrong means "not confirmed".
 */
final class KeyringPrompt implements Application.ActivityLifecycleCallbacks, ComponentCallbacks,
        NotificationCenter.NotificationCenterDelegate {

    /** Exactly once. */
    interface Done {
        void run(boolean confirmed);
    }

    private static final int REQUEST_CODE = 0x5781;

    private static KeyringPrompt active;

    private final Activity activity;
    private final Application application;
    private final Done done;
    private final CancellationSignal cancellation = new CancellationSignal();
    /** The system draws it over our activity. The other kind is an activity of its own, which stops ours. */
    private final boolean overlay = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R;
    private final int orientation;

    /** A second one while the first is open is not confirmed at once. */
    static void ask(Activity activity, CharSequence title, ScreenLockKey.Request request, Done done) {
        if (active != null || activity == null || activity.isFinishing() || activity.isDestroyed()) {
            done.run(false);
            return;
        }
        active = new KeyringPrompt(activity, done);
        active.start(title, request);
    }

    private KeyringPrompt(Activity activity, Done done) {
        this.activity = activity;
        this.done = done;
        application = activity.getApplication();
        orientation = activity.getResources().getConfiguration().orientation;
    }

    private void start(CharSequence title, ScreenLockKey.Request request) {
        application.registerActivityLifecycleCallbacks(this);
        application.registerComponentCallbacks(this);
        try {
            if (overlay) {
                showPrompt(title, request);
            } else {
                showLockScreen(title);
            }
        } catch (Exception e) {
            FileLog.e("keyring: can't ask for the screen lock: " + e.getClass().getName());
            finish(false);
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private void showPrompt(CharSequence title, ScreenLockKey.Request request) {
        new BiometricPrompt.Builder(activity)
                .setTitle(title)
                .setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG | Authenticators.DEVICE_CREDENTIAL)
                .setConfirmationRequired(false)
                .build()
                .authenticate(new BiometricPrompt.CryptoObject(request.cipher()), cancellation, activity.getMainExecutor(),
                        new BiometricPrompt.AuthenticationCallback() {
                            @Override
                            public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                                finish(true);
                            }

                            @Override
                            public void onAuthenticationError(int code, CharSequence message) {
                                finish(false);
                            }
                        });
    }

    @SuppressWarnings("deprecation")
    private void showLockScreen(CharSequence title) {
        KeyguardManager manager = (KeyguardManager) activity.getSystemService(Context.KEYGUARD_SERVICE);
        Intent intent = manager == null ? null : manager.createConfirmDeviceCredentialIntent(title, null);
        if (intent == null) {
            finish(false);
            return;
        }
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.onActivityResultReceived);
        activity.startActivityForResult(intent, REQUEST_CODE);
    }

    private void finish(boolean confirmed) {
        if (active != this) {
            return;
        }
        active = null;
        application.unregisterActivityLifecycleCallbacks(this);
        application.unregisterComponentCallbacks(this);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.onActivityResultReceived);
        if (!confirmed) {
            cancellation.cancel();
        }
        done.run(confirmed && !activity.isFinishing() && !activity.isDestroyed());
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if ((int) args[0] == REQUEST_CODE) {
            boolean confirmed = (int) args[1] == Activity.RESULT_OK;
            // The result comes before the activity is resumed
            AndroidUtilities.runOnUIThread(() -> finish(confirmed));
        }
    }

    // Not every version of Android closes the prompt when the app goes away or the phone is turned

    @Override
    public void onActivityStopped(@NonNull Activity stopped) {
        if (overlay && stopped == activity) {
            finish(false);
        }
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration configuration) {
        if (overlay && configuration.orientation != orientation) {
            finish(false);
        }
    }

    @Override
    public void onActivityDestroyed(@NonNull Activity destroyed) {
        if (destroyed == activity) {
            finish(false);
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
    public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle state) {
    }

    @Override
    public void onLowMemory() {
    }
}
