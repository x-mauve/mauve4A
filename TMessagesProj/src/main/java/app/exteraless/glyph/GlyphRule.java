package app.exteraless.glyph;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** Which zones light up for an event type or a chat, and how they animate. */
public final class GlyphRule {

    public static final GlyphRule DEFAULT = new GlyphRule(true, Collections.emptySet());

    /** A disabled rule keeps the glyphs dark. */
    public final boolean enabled;
    /** Zone ids. An empty set stands for every zone of the device. */
    public final Set<String> zones;
    /** One-shot animation for messages, null for the default. */
    public final GlyphAnimation messageAnimation;
    /** Lasting animation for calls and voice recording, null for the default. */
    public final GlyphAnimation lastingAnimation;
    /** How bright the rule lights the glyphs, null for the default. */
    public final GlyphBrightness brightness;
    /** Whether the recording timer starts over every minute. */
    public final boolean timerLoop;
    /** Speed of the message animation, null for the default. */
    public final GlyphSpeed messageSpeed;
    /** Speed of the call and recording animation, null for the default. */
    public final GlyphSpeed lastingSpeed;
    /** How many times a message plays its animation, 1..3. */
    public final int repeats;
    /** A chat rule's own brightness for calls, null to follow {@link #brightness}. */
    public final GlyphBrightness lastingBrightness;

    public GlyphRule(boolean enabled, Set<String> zones) {
        this(enabled, zones, null, null);
    }

    public GlyphRule(boolean enabled, Set<String> zones,
                     GlyphAnimation messageAnimation, GlyphAnimation lastingAnimation) {
        this(enabled, zones, messageAnimation, lastingAnimation, null);
    }

    public GlyphRule(boolean enabled, Set<String> zones, GlyphAnimation messageAnimation,
                     GlyphAnimation lastingAnimation, GlyphBrightness brightness) {
        this(enabled, zones, messageAnimation, lastingAnimation, brightness, false);
    }

    public GlyphRule(boolean enabled, Set<String> zones, GlyphAnimation messageAnimation,
                     GlyphAnimation lastingAnimation, GlyphBrightness brightness,
                     boolean timerLoop) {
        this(enabled, zones, messageAnimation, lastingAnimation, brightness, timerLoop,
                null, null, 1);
    }

    public GlyphRule(boolean enabled, Set<String> zones, GlyphAnimation messageAnimation,
                     GlyphAnimation lastingAnimation, GlyphBrightness brightness, boolean timerLoop,
                     GlyphSpeed messageSpeed, GlyphSpeed lastingSpeed, int repeats) {
        this(enabled, zones, messageAnimation, lastingAnimation, brightness, timerLoop,
                messageSpeed, lastingSpeed, repeats, null);
    }

    public GlyphRule(boolean enabled, Set<String> zones, GlyphAnimation messageAnimation,
                     GlyphAnimation lastingAnimation, GlyphBrightness brightness, boolean timerLoop,
                     GlyphSpeed messageSpeed, GlyphSpeed lastingSpeed, int repeats,
                     GlyphBrightness lastingBrightness) {
        this.enabled = enabled;
        this.zones = zones == null || zones.isEmpty()
                ? Collections.emptySet()
                : Collections.unmodifiableSet(new LinkedHashSet<>(zones));
        this.messageAnimation = messageAnimation;
        this.lastingAnimation = lastingAnimation;
        this.brightness = brightness;
        this.timerLoop = timerLoop;
        this.messageSpeed = messageSpeed;
        this.lastingSpeed = lastingSpeed;
        this.repeats = Math.max(1, Math.min(GlyphEffects.REPEATS_MAX, repeats));
        this.lastingBrightness = lastingBrightness;
    }

    /** The message animation, or the default when none is stored or the stored one only lasts. */
    public GlyphAnimation messageAnimationOrDefault() {
        return messageAnimation == null || !messageAnimation.supportsOneShot()
                ? GlyphAnimation.DEFAULT_ONE_SHOT
                : messageAnimation;
    }

    /** The lasting animation when it fits the event, or the default otherwise. */
    public GlyphAnimation lastingAnimationOrDefault(GlyphEvent event) {
        return lastingAnimation == null || !lastingAnimation.fits(event)
                ? GlyphAnimation.DEFAULT_LASTING
                : lastingAnimation;
    }

    /** The stored level, or the default when none is stored or the stored one is unknown. */
    public GlyphBrightness brightnessOrDefault() {
        return brightness == null ? GlyphBrightness.DEFAULT : brightness;
    }

    /** The level calls play at: the rule's own call level, or the message level without one. */
    public GlyphBrightness lastingBrightnessOrDefault() {
        return lastingBrightness == null ? brightnessOrDefault() : lastingBrightness;
    }

    public GlyphSpeed messageSpeedOrDefault() {
        return messageSpeed == null ? GlyphSpeed.DEFAULT : messageSpeed;
    }

    public GlyphSpeed lastingSpeedOrDefault() {
        return lastingSpeed == null ? GlyphSpeed.DEFAULT : lastingSpeed;
    }

    /**
     * The rule as the glyphs play it. Basic mode hides the fine settings, so it
     * plays the nearest step, a single run and one brightness for messages and
     * calls, while the stored values stay.
     */
    public GlyphRule effective(boolean advanced) {
        if (advanced) {
            return this;
        }
        return new GlyphRule(enabled, zones, messageAnimation, lastingAnimation,
                brightness == null ? null : brightness.snapped(), timerLoop,
                messageSpeed == null ? null : messageSpeed.snapped(),
                lastingSpeed == null ? null : lastingSpeed.snapped(), 1, null);
    }

    /** What a message plays, for {@code unread} notifications from its chat. */
    GlyphEffect messageEffect(int unread) {
        GlyphAnimation animation = messageAnimationOrDefault();
        return withMessageSettings(animation, animation.oneShotEffect(unread));
    }

    /** What a message plays on the Glyph Matrix: the unread number, held on screen. */
    GlyphEffect matrixCountEffect() {
        return brightnessOrDefault().apply(GlyphEffects.COUNT_HOLD);
    }

    /** What a call or a recording plays while it lasts. */
    GlyphEffect lastingEffect(GlyphEvent event) {
        GlyphAnimation animation = lastingAnimationOrDefault(event);
        return withLastingSettings(animation, animation.lastingEffect(timerLoop));
    }

    /** What the Glyph Matrix draws for the event. */
    GlyphMatrixScene matrixScene(GlyphEvent event, boolean preview) {
        GlyphAnimation animation = event == GlyphEvent.MESSAGE
                ? messageAnimationOrDefault()
                : lastingAnimationOrDefault(event);
        if (event != GlyphEvent.RECORDING) {
            return usesFullMatrix(animation) ? GlyphMatrixScene.FULL : GlyphMatrixScene.ICON;
        }
        GlyphEffect light = lastingBrightnessOrDefault().apply(GlyphEffects.SOLID);
        switch (animation) {
            case VOICE:
                // The level stays raw: brightness must dim the bars, not shorten them.
                return GlyphMatrixScene.voice(
                        preview ? GlyphEffects.VOICE_PREVIEW : GlyphEffects.VOICE, light);
            case TIMER:
                return GlyphMatrixScene.timer(light);
            default:
                return usesFullMatrix(animation) ? GlyphMatrixScene.FULL : GlyphMatrixScene.ICON;
        }
    }

    private static boolean usesFullMatrix(GlyphAnimation animation) {
        return animation == GlyphAnimation.FIREWORKS || animation == GlyphAnimation.SNOWFALL;
    }

    /** What the editor plays: stand-ins for Count, Voice and the timer. */
    GlyphEffect previewEffect(GlyphEvent event) {
        if (event == GlyphEvent.MESSAGE) {
            return messageEffect(GlyphEffects.COUNT_PREVIEW);
        }
        GlyphAnimation animation = lastingAnimationOrDefault(event);
        return withLastingSettings(animation, animation.previewLastingEffect(timerLoop));
    }

    private GlyphEffect withMessageSettings(GlyphAnimation animation, GlyphEffect effect) {
        GlyphEffect timed = messageSpeedOrDefault().apply(effect);
        if (animation.supportsRepeats()) {
            timed = GlyphEffects.repeat(timed, repeats);
        }
        return brightnessOrDefault().apply(timed);
    }

    private GlyphEffect withLastingSettings(GlyphAnimation animation, GlyphEffect effect) {
        GlyphEffect timed = animation.supportsSpeed() ? lastingSpeedOrDefault().apply(effect) : effect;
        return lastingBrightnessOrDefault().apply(timed);
    }
}
