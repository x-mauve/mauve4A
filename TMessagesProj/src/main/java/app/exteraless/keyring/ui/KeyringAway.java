package app.exteraless.keyring.ui;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentCallbacks;
import android.content.res.Configuration;
import android.os.Bundle;

import androidx.annotation.NonNull;

/**
 * Tells a window with a secret that the person is gone from it: the app left the screen, or the phone was turned,
 * which doesn't recreate the activity. Once, UI thread only.
 */
final class KeyringAway implements Application.ActivityLifecycleCallbacks, ComponentCallbacks {

    private final Activity activity;
    private final boolean onPause;
    private final Runnable gone;
    private final int orientation;
    private boolean watching = true;

    /** @param onPause a pause is enough, and it doesn't take the app to leave the screen */
    KeyringAway(Activity activity, boolean onPause, Runnable gone) {
        this.activity = activity;
        this.onPause = onPause;
        this.gone = gone;
        orientation = activity.getResources().getConfiguration().orientation;
        activity.getApplication().registerActivityLifecycleCallbacks(this);
        activity.getApplication().registerComponentCallbacks(this);
    }

    void stop() {
        watching = false;
        activity.getApplication().unregisterActivityLifecycleCallbacks(this);
        activity.getApplication().unregisterComponentCallbacks(this);
    }

    private void go() {
        if (watching) {
            stop();
            gone.run();
        }
    }

    @Override
    public void onActivityPaused(@NonNull Activity paused) {
        if (onPause && paused == activity) {
            go();
        }
    }

    @Override
    public void onActivityStopped(@NonNull Activity stopped) {
        if (stopped == activity) {
            go();
        }
    }

    @Override
    public void onActivityDestroyed(@NonNull Activity destroyed) {
        if (destroyed == activity) {
            go();
        }
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration configuration) {
        if (configuration.orientation != orientation) {
            go();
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
    public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle state) {
    }

    @Override
    public void onLowMemory() {
    }
}
