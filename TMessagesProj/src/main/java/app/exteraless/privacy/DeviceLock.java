package app.exteraless.privacy;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.hardware.biometrics.BiometricManager.Authenticators;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;

import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;

/**
 * Asks for the screen lock of the device: a fingerprint, a face, or the PIN.
 * Uses the platform directly, because an AndroidX prompt takes over the callback of any other
 * prompt in the activity, and bots keep theirs. Main thread only.
 */
public final class DeviceLock {

    private static final int REQUEST_CODE = 0x5780;

    private static Request active;

    private DeviceLock() {
    }

    public static boolean isSet(Context context) {
        final KeyguardManager manager = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
        return manager != null && manager.isDeviceSecure();
    }

    /** Runs the callback only when the owner is confirmed. Replaces a request that is still open. */
    public static void confirm(Activity activity, String title, Runnable onConfirmed) {
        if (active != null) {
            active.finish(false);
        }
        active = new Request(activity, title, onConfirmed);
        active.start();
    }

    private static final class Request implements NotificationCenter.NotificationCenterDelegate {

        private final Activity activity;
        private final String title;
        private final Runnable onConfirmed;
        private final CancellationSignal cancellation = new CancellationSignal();

        Request(Activity activity, String title, Runnable onConfirmed) {
            this.activity = activity;
            this.title = title;
            this.onConfirmed = onConfirmed;
        }

        void start() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    showPrompt();
                    return;
                } catch (Exception e) {
                    FileLog.e(e);
                }
            }
            showLockScreen();
        }

        @RequiresApi(Build.VERSION_CODES.R)
        private void showPrompt() {
            new BiometricPrompt.Builder(activity)
                    .setTitle(title)
                    // Weak also covers face unlock on most phones
                    .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK | Authenticators.DEVICE_CREDENTIAL)
                    .setConfirmationRequired(false)
                    .build()
                    .authenticate(cancellation, activity.getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                            finish(true);
                        }

                        @Override
                        public void onAuthenticationError(int code, CharSequence message) {
                            if (active != Request.this) {
                                return;
                            }
                            if (code == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED
                                    || code == BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                                finish(false);
                            } else {
                                FileLog.d("DeviceLock prompt failed: " + code + " " + message);
                                showLockScreen();
                            }
                        }
                    });
        }

        /** The system screen that takes the PIN, and a fingerprint where the system supports it there. */
        @SuppressWarnings("deprecation")
        private void showLockScreen() {
            final KeyguardManager manager = (KeyguardManager) activity.getSystemService(Context.KEYGUARD_SERVICE);
            final Intent intent = manager == null ? null : manager.createConfirmDeviceCredentialIntent(title, null);
            if (intent == null) {
                finish(false);
                return;
            }
            NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.onActivityResultReceived);
            try {
                activity.startActivityForResult(intent, REQUEST_CODE);
            } catch (Exception e) {
                FileLog.e(e);
                finish(false);
            }
        }

        @Override
        public void didReceivedNotification(int id, int account, Object... args) {
            if ((int) args[0] == REQUEST_CODE) {
                final boolean confirmed = (int) args[1] == Activity.RESULT_OK;
                // The result comes before the activity is resumed
                AndroidUtilities.runOnUIThread(() -> finish(confirmed));
            }
        }

        void finish(boolean confirmed) {
            if (active != this) {
                return;
            }
            active = null;
            NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.onActivityResultReceived);
            if (confirmed) {
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    onConfirmed.run();
                }
            } else {
                cancellation.cancel();
            }
        }
    }
}
