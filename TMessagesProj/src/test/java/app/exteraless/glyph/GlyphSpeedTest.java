package app.exteraless.glyph;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GlyphSpeedTest {

    private static final GlyphChannel SINGLE = GlyphChannel.layout(1)[0];

    @Test
    public void ofClampsToRange() {
        assertEquals(1, GlyphSpeed.of(0).tenths);
        assertEquals(20, GlyphSpeed.of(25).tenths);
        assertEquals(13, GlyphSpeed.of(13).tenths);
    }

    @Test
    public void labelShowsOneDecimal() {
        assertEquals("1.3×", GlyphSpeed.of(13).label());
        assertEquals("0.1×", GlyphSpeed.of(1).label());
        assertEquals("2.0×", GlyphSpeed.of(20).label());
        assertEquals("1.0×", GlyphSpeed.DEFAULT.label());
    }

    @Test
    public void stepsAreSlowNormalFast() {
        assertEquals(3, GlyphSpeed.stepCount());
        assertEquals(6, GlyphSpeed.step(0));
        assertEquals(10, GlyphSpeed.step(1));
        assertEquals(16, GlyphSpeed.step(2));
    }

    @Test
    public void nearestStepTieGoesToTheFasterStep() {
        assertEquals(2, GlyphSpeed.of(13).nearestStep()); // 1.0 and 1.6 are both 0.3 away
        assertEquals(0, GlyphSpeed.of(1).nearestStep());
        assertEquals(1, GlyphSpeed.of(9).nearestStep());
        assertEquals(16, GlyphSpeed.of(20).snapped().tenths);
    }

    @Test
    public void defaultSpeedReturnsTheEffectItself() {
        GlyphEffect effect = GlyphAnimation.FADE.oneShotEffect();
        assertSame(effect, GlyphSpeed.DEFAULT.apply(effect));
    }

    @Test
    public void halfSpeedStretchesTime() {
        GlyphEffect effect = GlyphAnimation.FADE.oneShotEffect();
        GlyphEffect slow = GlyphSpeed.of(5).apply(effect);
        assertEquals(effect.durationMs() * 2, slow.durationMs());
        assertEquals(effect.brightness(100, SINGLE), slow.brightness(200, SINGLE));
        assertEquals(0, slow.brightness(slow.durationMs(), SINGLE));
    }

    @Test
    public void fastSpeedEndsDarkAtItsDuration() {
        for (GlyphAnimation animation : GlyphAnimation.oneShot()) {
            GlyphEffect fast = GlyphSpeed.of(16).apply(animation.oneShotEffect());
            assertEquals(animation.id, 0, fast.brightness(fast.durationMs(), SINGLE));
        }
    }

    @Test
    public void speedKeepsEndlessEffectsEndless() {
        assertEquals(-1, GlyphSpeed.of(3).apply(GlyphAnimation.BREATHE.lastingEffect()).durationMs());
        assertEquals(-1, GlyphSpeed.of(20).apply(GlyphAnimation.WAVE.lastingEffect()).durationMs());
    }

    @Test
    public void repeatOnceReturnsTheEffectItself() {
        GlyphEffect effect = GlyphAnimation.PULSE.oneShotEffect();
        assertSame(effect, GlyphEffects.repeat(effect, 1));
        assertSame(effect, GlyphEffects.repeat(effect, 0));
    }

    @Test
    public void repeatPlaysAgainAfterAGap() {
        GlyphEffect effect = GlyphAnimation.FADE.oneShotEffect();
        long d = effect.durationMs();
        GlyphEffect twice = GlyphEffects.repeat(effect, 2);
        assertEquals(d * 2 + GlyphEffects.REPEAT_GAP_MS, twice.durationMs());
        assertEquals(effect.brightness(100, SINGLE), twice.brightness(100, SINGLE));
        assertEquals(0, twice.brightness(d + GlyphEffects.REPEAT_GAP_MS / 2, SINGLE));
        assertEquals(effect.brightness(100, SINGLE),
                twice.brightness(d + GlyphEffects.REPEAT_GAP_MS + 100, SINGLE));
        assertEquals(0, twice.brightness(twice.durationMs(), SINGLE));
        assertEquals(0, twice.brightness(-1, SINGLE));
    }

    @Test
    public void repeatIsCappedAtThree() {
        GlyphEffect effect = GlyphAnimation.FADE.oneShotEffect();
        long d = effect.durationMs();
        assertEquals(d * 3 + GlyphEffects.REPEAT_GAP_MS * 2,
                GlyphEffects.repeat(effect, 7).durationMs());
    }

    @Test
    public void repeatLeavesEndlessEffectsAlone() {
        GlyphEffect breathe = GlyphAnimation.BREATHE.lastingEffect();
        assertSame(breathe, GlyphEffects.repeat(breathe, 3));
    }

    @Test
    public void speedAndRepeatsSupport() {
        assertFalse(GlyphAnimation.VOICE.supportsSpeed());
        assertFalse(GlyphAnimation.TIMER.supportsSpeed());
        assertFalse(GlyphAnimation.SOLID.supportsSpeed());
        assertTrue(GlyphAnimation.BREATHE.supportsSpeed());
        assertTrue(GlyphAnimation.COUNT.supportsSpeed());
        assertFalse(GlyphAnimation.COUNT.supportsRepeats());
        assertFalse(GlyphAnimation.BREATHE.supportsRepeats()); // lasting only
        assertTrue(GlyphAnimation.PULSE.supportsRepeats());
        assertTrue(GlyphAnimation.WAVE.supportsRepeats());
    }
}
