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
 * Glyph Matrix: shows the icon for the event, the app logo when there is none,
 * and plays the rule's effect over it frame by frame. Pixels take part in the
 * effect through {@link GlyphChannel#matrix}.
 */
final class MatrixGlyphEngine implements GlyphEngine {

    /** A full matrix frame is a bigger binder call than a strip frame, so it runs at 25 fps. */
    private static final long FRAME_MS = 40;

    /** Stops a lasting effect after ten minutes in case the stop event never comes. */
    private static final long MAX_LASTING_MS = 10 * 60 * 1000L;

    /** A play request older than this is dropped when the service finally connects. */
    private static final long PENDING_PLAY_MS = 2000;

    /** A bind that has not produced a usable service by then is retried on the next play. */
    private static final long REBIND_AFTER_MS = 5000;

    private final Context context;
    private final GlyphDevice device;
    private final Handler handler = new Handler(Looper.getMainLooper());
    /** Matrix size, 0 when the device does not report one. */
    private final int side;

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
    /** Where each LED sits, null when the matrix size is unknown. */
    private final GlyphChannel[] channels;
    private final int[] frame;
    /** Voice bars, null when the matrix size is unknown. */
    private final GlyphMatrixBars bars;
    /** Recording timer ring, null when the matrix size is unknown. */
    private final GlyphMatrixTimer timer;

    /** What the matrix is drawing for the current play. */
    private GlyphMatrixScene scene;
    /** The picture of the effect that is playing. */
    private GlyphMatrixImage current;
    private GlyphEffect effect;
    private long effectStartedAt;

    private GlyphEffect pendingEffect;
    private GlyphEvent pendingEvent;
    /** The scene to draw for the pending play, null for the event picture. */
    private GlyphMatrixScene pendingScene;
    private long pendingAt;

    /** The last number picture, so a burst of messages does not reparse it. */
    private int lastNumber;
    private GlyphMatrixImage lastNumberImage;

    private final Runnable frameRunnable = this::renderFrame;

    MatrixGlyphEngine(Context context, GlyphDevice device) {
        this.context = context.getApplicationContext();
        this.device = device;
        side = matrixSide();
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
            channels = null;
            frame = null;
            bars = null;
            timer = null;
        } else {
            logo = GlyphMatrixImage.parse(logoRows);
            channels = GlyphChannel.matrix(side);
            frame = new int[side * side];
            bars = new GlyphMatrixBars(side);
            timer = new GlyphMatrixTimer(side);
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
    public void play(Set<String> zoneIds, GlyphEffect effect, GlyphEvent event, GlyphMatrixScene scene) {
        if (effect == null) {
            return;
        }
        handler.post(() -> playNow(effect, event, scene));
    }

    @Override
    public void stopEffect() {
        handler.post(() -> {
            pendingEffect = null;
            pendingEvent = null;
            pendingScene = null;
            finishEffect();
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
        GlyphMatrixScene pendingGlyphScene = pendingScene;
        boolean fresh = SystemClock.uptimeMillis() - pendingAt < PENDING_PLAY_MS;
        pendingEffect = null;
        pendingEvent = null;
        pendingScene = null;
        if (pending != null && fresh) {
            playNow(pending, pendingGlyphEvent, pendingGlyphScene);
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

    private void playNow(GlyphEffect effect, GlyphEvent event, GlyphMatrixScene scene) {
        if (!registered) {
            pendingEffect = effect;
            pendingEvent = event;
            pendingScene = scene;
            pendingAt = SystemClock.uptimeMillis();
            if (bound && pendingAt - boundAt > REBIND_AFTER_MS) {
                releaseBinding();
            }
            bind();
            return;
        }
        handler.removeCallbacks(frameRunnable);
        GlyphMatrixScene playing = scene != null ? scene : GlyphMatrixScene.ICON;
        GlyphMatrixImage numberPicture =
                playing.kind == GlyphMatrixScene.Kind.NUMBER && playing.number > 0
                        ? numberImage(playing.number)
                        : null;
        current = numberPicture != null ? numberPicture : event == null ? logo : images.get(event);
        this.scene = playing;
        if (playing.kind == GlyphMatrixScene.Kind.VOICE && bars != null) {
            bars.reset();
        }
        this.effect = effect;
        effectStartedAt = SystemClock.uptimeMillis();
        renderFrame();
    }

    /** The picture for an unread number, reusing the last one when it is the same. */
    private GlyphMatrixImage numberImage(int number) {
        int clamped = Math.min(Math.max(number, 1), GlyphMatrixDigits.MAX + 1);
        if (clamped == lastNumber && lastNumberImage != null) {
            return lastNumberImage;
        }
        String[] rows = GlyphMatrixDigits.rows(clamped, side);
        if (rows == null) {
            return null;
        }
        lastNumber = clamped;
        lastNumberImage = GlyphMatrixImage.parse(rows);
        return lastNumberImage;
    }

    private void renderFrame() {
        GlyphEffect currentEffect = effect;
        if (currentEffect == null) {
            return;
        }
        long t = SystemClock.uptimeMillis() - effectStartedAt;
        long duration = currentEffect.durationMs();
        if (duration >= 0 && t >= duration || duration < 0 && t >= MAX_LASTING_MS) {
            finishEffect();
            return;
        }
        GlyphMatrixScene playing = scene != null ? scene : GlyphMatrixScene.ICON;
        if (!registered || frame == null
                || current == null && playing.kind != GlyphMatrixScene.Kind.FULL) {
            effect = null;
            return;
        }
        switch (playing.kind) {
            case VOICE:
                bars.render(t, GlyphEffects.voiceLevel(playing.level, t),
                        playing.light.brightness(t, channels[0]), frame);
                break;
            case TIMER:
                timer.render(currentEffect, playing.light, t, frame);
                break;
            case FULL:
                for (int i = 0; i < channels.length; i++) {
                    frame[i] = Math.max(0, Math.min(GlyphEffects.MAX_BRIGHTNESS,
                            currentEffect.brightness(t, channels[i])));
                }
                break;
            case ICON:
            case NUMBER:
            default:
                current.render(currentEffect, t, channels, frame);
                break;
        }
        try {
            // The app layer sits below Glyph Toys, so the two never fight over the matrix.
            manager.setAppMatrixFrame(frame);
        } catch (Throwable e) {
            FileLog.e(e);
            effect = null;
            return;
        }
        handler.postDelayed(frameRunnable, FRAME_MS);
    }

    private void finishEffect() {
        effect = null;
        handler.removeCallbacks(frameRunnable);
        hideImage();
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
        pendingScene = null;
        hideImage();
        releaseBinding();
    }

    /** Forgets the current binding and everything that depended on it. */
    private void releaseBinding() {
        generation++;
        effect = null;
        handler.removeCallbacks(frameRunnable);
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
