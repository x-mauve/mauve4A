package app.exteraless.glyph;

import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.nothing.ketchum.Common;
import com.nothing.ketchum.GlyphMatrixManager;

import org.telegram.messenger.FileLog;

import java.util.EnumMap;
import java.util.Set;

/**
 * Glyph Matrix: shows an icon for the event, the app logo when there is none.
 * There are no zones to pick, so an effect only decides between a timed picture
 * and a breathing one.
 */
final class MatrixGlyphEngine implements GlyphEngine {

    /** How long the picture stays up for a finite effect. */
    private static final long IMAGE_SHOW_MS = 3000L;

    /** Picture brightness, 0..255. */
    private static final long BREATH_STEP_MS = 120L;
    private static final int BREATH_STEP = 10;
    private static final int BREATH_MIN = 12;
    private static final int BREATH_MAX = 255;

    /** Stops the breathing after about ten minutes in case the stop event never comes. */
    private static final int MAX_BREATH_STEPS = 5000;

    private static final int MAX_LED = 4095;

    /** A play request older than this is dropped when the service finally connects. */
    private static final long PENDING_PLAY_MS = 2000;

    /** A bind that has not produced a usable service by then is retried on the next play. */
    private static final long REBIND_AFTER_MS = 5000;

    private final Context context;
    private final GlyphDevice device;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private GlyphMatrixManager manager;
    /** Bumped on every bind and unbind, so callbacks of an old binding are ignored. */
    private int generation;
    private boolean bound;
    private long boundAt;
    private boolean registered;

    /** A picture per event, empty when the matrix size is unknown. */
    private final EnumMap<GlyphEvent, GlyphMatrixImage> images;
    /** The picture for a play without a specific event. */
    private final GlyphMatrixImage logo;
    private final int[] frame;

    /** The picture of the effect that is playing. */
    private GlyphMatrixImage current;

    private boolean breathing;
    private int breathBrightness = BREATH_MAX;
    private int breathDirection = -1;
    private int breathSteps;

    private GlyphEffect pendingEffect;
    private GlyphEvent pendingEvent;
    private long pendingAt;

    private final Runnable hideImageRunnable = this::hideImage;

    private final Runnable breathRunnable = new Runnable() {
        @Override
        public void run() {
            if (!breathing || !registered) {
                return;
            }
            if (breathSteps++ > MAX_BREATH_STEPS) {
                stopBreathing();
                return;
            }
            breathBrightness += breathDirection * BREATH_STEP;
            if (breathBrightness <= BREATH_MIN) {
                breathBrightness = BREATH_MIN;
                breathDirection = 1;
            } else if (breathBrightness >= BREATH_MAX) {
                breathBrightness = BREATH_MAX;
                breathDirection = -1;
            }
            showImage(breathBrightness);
            handler.postDelayed(this, BREATH_STEP_MS);
        }
    };

    MatrixGlyphEngine(Context context, GlyphDevice device) {
        this.context = context.getApplicationContext();
        this.device = device;
        int side = matrixSide();
        images = new EnumMap<>(GlyphEvent.class);
        for (GlyphEvent event : GlyphEvent.values()) {
            String[] rows = GlyphMatrixIcons.forEvent(event, side);
            if (rows != null) {
                images.put(event, GlyphMatrixImage.parse(rows));
            }
        }
        String[] logoRows = GlyphMatrixIcons.forEvent(null, side);
        if (logoRows == null) {
            FileLog.e("glyph: no icons for a matrix with side " + side);
            logo = null;
            frame = null;
        } else {
            logo = GlyphMatrixImage.parse(logoRows);
            frame = new int[side * side];
        }
    }

    @Override
    public void start() {
        handler.post(this::bind);
    }

    @Override
    public void stop() {
        handler.post(this::unbind);
    }

    @Override
    public void play(Set<String> zoneIds, GlyphEffect effect, GlyphEvent event) {
        if (effect == null) {
            return;
        }
        handler.post(() -> playNow(effect, event));
    }

    @Override
    public void stopEffect() {
        handler.post(() -> {
            pendingEffect = null;
            pendingEvent = null;
            stopBreathing();
        });
    }

    private void bind() {
        if (bound) {
            return;
        }
        try {
            final int bindGeneration = ++generation;
            manager = GlyphMatrixManager.getInstance(context);
            manager.init(new GlyphMatrixManager.Callback() {
                @Override
                public void onServiceConnected(ComponentName componentName) {
                    handler.post(() -> onConnected(bindGeneration));
                }

                @Override
                public void onServiceDisconnected(ComponentName componentName) {
                    handler.post(() -> onDisconnected(bindGeneration));
                }
            });
            bound = true;
            boundAt = SystemClock.uptimeMillis();
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private void onConnected(int bindGeneration) {
        if (bindGeneration != generation) {
            return;
        }
        try {
            registered = manager.register(device.sdkDevice);
        } catch (Throwable t) {
            registered = false;
            FileLog.e(t);
        }
        if (!registered) {
            FileLog.e("glyph: the service refused to register " + device.sdkDevice);
            return;
        }
        GlyphEffect pending = pendingEffect;
        GlyphEvent pendingGlyphEvent = pendingEvent;
        boolean fresh = SystemClock.uptimeMillis() - pendingAt < PENDING_PLAY_MS;
        pendingEffect = null;
        pendingEvent = null;
        if (pending != null && fresh) {
            playNow(pending, pendingGlyphEvent);
        }
    }

    private void onDisconnected(int bindGeneration) {
        if (bindGeneration != generation) {
            return;
        }
        // The SDK drops its service reference and never reconnects, so let go of
        // the binding too. The next play() binds again.
        releaseBinding();
    }

    private void playNow(GlyphEffect effect, GlyphEvent event) {
        if (!registered) {
            pendingEffect = effect;
            pendingEvent = event;
            pendingAt = SystemClock.uptimeMillis();
            if (bound && pendingAt - boundAt > REBIND_AFTER_MS) {
                releaseBinding();
            }
            bind();
            return;
        }
        handler.removeCallbacks(breathRunnable);
        handler.removeCallbacks(hideImageRunnable);
        current = event == null ? logo : images.get(event);
        if (effect.durationMs() >= 0) {
            breathing = false;
            showImage(BREATH_MAX);
            handler.postDelayed(hideImageRunnable, IMAGE_SHOW_MS);
        } else {
            breathing = true;
            breathSteps = 0;
            breathBrightness = BREATH_MAX;
            breathDirection = -1;
            handler.post(breathRunnable);
        }
    }

    private void stopBreathing() {
        breathing = false;
        handler.removeCallbacks(breathRunnable);
        handler.removeCallbacks(hideImageRunnable);
        hideImage();
    }

    private void showImage(int brightness) {
        if (!registered || current == null) {
            return;
        }
        int value = MAX_LED * Math.max(0, Math.min(BREATH_MAX, brightness)) / BREATH_MAX;
        current.render(value, frame);
        try {
            // The app layer sits below Glyph Toys, so the two never fight over the matrix.
            manager.setAppMatrixFrame(frame);
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private static int matrixSide() {
        try {
            return Common.getDeviceMatrixLength();
        } catch (Throwable t) {
            FileLog.e(t);
            return 0;
        }
    }

    private void hideImage() {
        if (!registered) {
            return;
        }
        try {
            manager.closeAppMatrix();
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private void unbind() {
        pendingEffect = null;
        pendingEvent = null;
        hideImage();
        releaseBinding();
    }

    /** Forgets the current binding and everything that depended on it. */
    private void releaseBinding() {
        generation++;
        breathing = false;
        handler.removeCallbacks(breathRunnable);
        handler.removeCallbacks(hideImageRunnable);
        registered = false;
        if (bound) {
            bound = false;
            try {
                manager.unInit();
            } catch (Throwable t) {
                FileLog.e(t);
            }
        }
    }
}
