package app.exteraless.glyph;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import org.telegram.messenger.ApplicationLoader;

import java.util.Set;

/**
 * Entry point for Nothing Glyph support. Decides when the glyphs light up and
 * leaves the hardware to a {@link GlyphEngine}.
 */
public final class GlyphController {

    private static volatile GlyphController instance;

    public static GlyphController getInstance() {
        GlyphController local = instance;
        if (local == null) {
            synchronized (GlyphController.class) {
                local = instance;
                if (local == null) {
                    local = instance = new GlyphController();
                }
            }
        }
        return local;
    }

    /** Binding right after a reboot can fail silently, so give the system a moment. */
    private static final long START_DELAY_MS = 3000L;

    /**
     * A batch of messages is reported one by one within a few milliseconds.
     * Restarting the same flash for each of them would only make it stutter.
     */
    private static final long RETRIGGER_GUARD_MS = 300L;

    /** How long a preview of a lasting animation keeps running. */
    private static final long PREVIEW_LASTING_MS = 3000L;

    /** Full scale of the record button wave; both recorders report on that scale. */
    private static final double RECORDING_FULL_SCALE = 1800d;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean initialized;
    private GlyphEngine engine;

    private boolean recordingActive;
    private boolean callActive;
    private long callDialogId;
    /** The call or recording the glyphs are lit for, null when there is none. */
    private GlyphEvent activeEvent;
    private long lastFlashAt;
    private Set<String> lastFlashZones;
    /** Count shown last time, so a burst can still raise it. */
    private int lastShownCount;

    private final Runnable startRunnable = () -> {
        GlyphEngine local = activeEngine();
        if (local != null) {
            local.start();
        }
    };

    private final Runnable previewStopRunnable = () -> {
        // A real call or recording that started meanwhile owns the glyphs now.
        if (callActive || recordingActive) {
            return;
        }
        GlyphEngine local = activeEngine();
        if (local != null) {
            local.stopEffect();
        }
    };

    private GlyphController() {
    }

    public boolean isSupported() {
        return GlyphDevice.current().kind != GlyphDevice.Kind.NONE;
    }

    /** Safe to call repeatedly. Does nothing while the feature is off. */
    public synchronized void init() {
        if (initialized || !isSupported() || !GlyphConfig.enabled()) {
            return;
        }
        Context context = ApplicationLoader.applicationContext;
        if (context == null) {
            return;
        }
        if (engine == null) {
            GlyphDevice device = GlyphDevice.current();
            engine = device.kind == GlyphDevice.Kind.MATRIX
                    ? new MatrixGlyphEngine(context, device)
                    : new StripGlyphEngine(context, device);
        }
        initialized = true;
        handler.postDelayed(startRunnable, START_DELAY_MS);
    }

    /** Called when the feature is switched off in settings. */
    public synchronized void shutdown() {
        initialized = false;
        handler.removeCallbacks(startRunnable);
        handler.removeCallbacks(previewStopRunnable);
        if (engine != null) {
            engine.stop();
        }
        handler.post(() -> {
            recordingActive = false;
            callActive = false;
            callDialogId = 0;
            activeEvent = null;
            lastFlashAt = 0;
            lastFlashZones = null;
            lastShownCount = 0;
        });
    }

    /**
     * A message the client is about to notify about. Muted chats, the chat
     * that is open right now and filtered messages never get here. The
     * {@code unread} count is the number of unread notifications from that
     * chat, the new message included.
     */
    public void onMessageNotified(long dialogId, int account, int unread) {
        // Called on the notifications queue for every message, so bail out
        // early and decide on the controller thread.
        if (!GlyphConfig.enabled()) {
            return;
        }
        handler.post(() -> {
            GlyphEngine local = readyEngine();
            if (local == null) {
                return;
            }
            if (GlyphConfig.screenOffOnly() && isScreenOn()) {
                return;
            }
            // A call or a recording outranks a message and keeps the glyphs.
            if (callActive || recordingActive) {
                return;
            }
            GlyphRule rule = GlyphRules.resolve(GlyphEvent.MESSAGE, dialogId).effective(GlyphConfig.advanced());
            Set<String> zones = zonesOf(rule);
            if (zones == null) {
                return;
            }
            GlyphAnimation animation = rule.messageAnimationOrDefault();
            boolean showNumber = animation == GlyphAnimation.COUNT && isMatrix();
            long now = SystemClock.uptimeMillis();
            // A burst arrives with counts 1, 2, 3 a few ms apart. Restarting
            // Count while the first flash is still rising is invisible, but
            // dropping the higher count would show 1 instead of 3.
            // Past the cap more unread looks the same, so it must not retrigger.
            int shown = showNumber
                    ? Math.min(unread, GlyphMatrixDigits.MAX + 1)
                    : Math.min(unread, GlyphEffects.COUNT_MAX);
            boolean moreUnread = animation == GlyphAnimation.COUNT && shown > lastShownCount;
            if (!moreUnread && zones.equals(lastFlashZones) && now - lastFlashAt < RETRIGGER_GUARD_MS) {
                return;
            }
            lastFlashAt = now;
            lastFlashZones = zones;
            lastShownCount = shown;
            // A preview that is still running must not cut this flash short.
            handler.removeCallbacks(previewStopRunnable);
            local.play(zones, showNumber ? rule.matrixCountEffect() : rule.messageEffect(unread),
                    GlyphEvent.MESSAGE,
                    showNumber ? GlyphMatrixScene.number(unread)
                            : rule.matrixScene(GlyphEvent.MESSAGE, false));
        });
    }

    public void onRecordingStarted() {
        if (!GlyphConfig.enabled()) {
            return;
        }
        handler.post(() -> {
            // A new recording must never start at the level of the last one.
            GlyphVoiceLevel.SHARED.reset();
            // A disabled rule means the event is not tracked at all, so it
            // neither breathes nor holds back message flashes.
            if (!GlyphRules.resolve(GlyphEvent.RECORDING, 0).enabled) {
                return;
            }
            recordingActive = true;
            updateActiveEvent();
        });
    }

    public void onRecordingStopped() {
        // No config check: the glyphs must go dark even if the toggle was
        // flipped in the middle of a recording.
        handler.post(() -> {
            GlyphVoiceLevel.SHARED.reset();
            recordingActive = false;
            updateActiveEvent();
        });
    }

    /**
     * The microphone level of the recording, on the record button wave's scale.
     * Called on the audio thread for every buffer, so it must stay cheap and
     * must not post to the handler.
     */
    public void onRecordingLevel(double amplitude) {
        if (!GlyphConfig.enabled()) {
            return;
        }
        GlyphVoiceLevel.SHARED.push(
                (float) Math.min(1d, Math.max(0d, amplitude / RECORDING_FULL_SCALE)));
    }

    public void onIncomingCallStarted(long dialogId, int account) {
        if (!GlyphConfig.enabled()) {
            return;
        }
        handler.post(() -> {
            if (!GlyphRules.resolve(GlyphEvent.CALL, dialogId).enabled) {
                return;
            }
            callActive = true;
            callDialogId = dialogId;
            updateActiveEvent();
        });
    }

    /** The call was answered or declined, or the service died. Safe to call repeatedly. */
    public void onIncomingCallStopped() {
        handler.post(() -> {
            callActive = false;
            callDialogId = 0;
            updateActiveEvent();
        });
    }

    /**
     * Plays a rule from the settings the way {@code event} would show it. The
     * caller passes the rule as the user sees it, already through
     * {@link GlyphRule#effective}. An empty zone set stands for every zone. The
     * screen-off mode, the retrigger guard and the rule's own switch do not apply,
     * but a real call or recording keeps the glyphs.
     */
    public void preview(GlyphEvent event, GlyphRule rule) {
        handler.post(() -> {
            if (callActive || recordingActive) {
                return;
            }
            GlyphEngine local = readyEngine();
            if (local == null) {
                return;
            }
            handler.removeCallbacks(previewStopRunnable);
            Set<String> target = rule.zones.isEmpty() ? allZones() : rule.zones;
            boolean showNumber = event == GlyphEvent.MESSAGE
                    && rule.messageAnimationOrDefault() == GlyphAnimation.COUNT
                    && isMatrix();
            local.play(target,
                    showNumber ? rule.matrixCountEffect() : rule.previewEffect(event),
                    event,
                    showNumber ? GlyphMatrixScene.number(GlyphEffects.COUNT_PREVIEW)
                            : rule.matrixScene(event, true));
            if (event != GlyphEvent.MESSAGE) {
                handler.postDelayed(previewStopRunnable, PREVIEW_LASTING_MS);
            }
        });
    }

    /**
     * Lights the glyphs briefly at a brightness picked in the settings. A real
     * call or recording keeps the glyphs, just like a preview.
     */
    public void flashBrightness(Set<String> zones, GlyphBrightness brightness) {
        handler.post(() -> {
            if (callActive || recordingActive) {
                return;
            }
            GlyphEngine local = readyEngine();
            if (local == null) {
                return;
            }
            handler.removeCallbacks(previewStopRunnable);
            Set<String> target = zones == null || zones.isEmpty() ? allZones() : zones;
            local.play(target, (brightness != null ? brightness : GlyphBrightness.DEFAULT)
                    .apply(GlyphEffects.BRIGHTNESS_FLASH), null, GlyphMatrixScene.ICON);
        });
    }

    /**
     * The animation follows the most important ongoing event: a call outranks a
     * recording. It restarts whenever that event changes, so the zones and the
     * animation are always the ones of the event in charge.
     */
    private void updateActiveEvent() {
        GlyphEvent event = callActive ? GlyphEvent.CALL
                : recordingActive ? GlyphEvent.RECORDING : null;
        if (event == activeEvent) {
            return;
        }
        activeEvent = event;
        handler.removeCallbacks(previewStopRunnable);
        if (event == null) {
            GlyphEngine local = activeEngine();
            if (local != null) {
                local.stopEffect();
            }
            return;
        }
        GlyphEngine local = readyEngine();
        if (local != null) {
            long dialogId = event == GlyphEvent.CALL ? callDialogId : 0;
            GlyphRule rule = GlyphRules.resolve(event, dialogId).effective(GlyphConfig.advanced());
            Set<String> zones = zonesOf(rule);
            local.play(zones != null ? zones : allZones(), rule.lastingEffect(event), event,
                    rule.matrixScene(event, false));
        }
    }

    /** The engine, initializing it first if the feature is on. Null when glyphs are unavailable. */
    private GlyphEngine readyEngine() {
        if (!GlyphConfig.enabled()) {
            return null;
        }
        init();
        return activeEngine();
    }

    private synchronized GlyphEngine activeEngine() {
        return initialized ? engine : null;
    }

    /** Zones to light for a rule, or null when the rule is turned off. */
    private Set<String> zonesOf(GlyphRule rule) {
        if (!rule.enabled) {
            return null;
        }
        return rule.zones.isEmpty() ? allZones() : rule.zones;
    }

    private static Set<String> allZones() {
        return GlyphDevice.current().zoneIds();
    }

    /** True on the Glyph Matrix, which shows Count as a number instead of flashes. */
    private static boolean isMatrix() {
        return GlyphDevice.current().kind == GlyphDevice.Kind.MATRIX;
    }

    private boolean isScreenOn() {
        Context context = ApplicationLoader.applicationContext;
        if (context == null) {
            return true;
        }
        PowerManager powerManager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        return powerManager == null || powerManager.isInteractive();
    }
}
