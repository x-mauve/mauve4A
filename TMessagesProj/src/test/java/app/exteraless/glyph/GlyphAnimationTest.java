package app.exteraless.glyph;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class GlyphAnimationTest {

    @Test
    public void voiceFitsOnlyRecording() {
        assertTrue(GlyphAnimation.VOICE.fits(GlyphEvent.RECORDING));
        assertFalse(GlyphAnimation.VOICE.fits(GlyphEvent.CALL));
        assertFalse(GlyphAnimation.VOICE.fits(GlyphEvent.MESSAGE));
    }

    @Test
    public void lastingListsDependOnEvent() {
        assertFalse(GlyphAnimation.lasting(GlyphEvent.CALL).contains(GlyphAnimation.VOICE));
        assertFalse(GlyphAnimation.lasting(GlyphEvent.CALL).contains(GlyphAnimation.TIMER));
        List<GlyphAnimation> recording = GlyphAnimation.lasting(GlyphEvent.RECORDING);
        assertEquals(GlyphAnimation.VOICE, recording.get(recording.size() - 2));
        assertEquals(GlyphAnimation.TIMER, recording.get(recording.size() - 1));
        assertFalse(GlyphAnimation.lasting(GlyphEvent.MESSAGE).contains(GlyphAnimation.VOICE));
        assertFalse(GlyphAnimation.lasting(GlyphEvent.MESSAGE).contains(GlyphAnimation.TIMER));
    }

    @Test
    public void voiceRuleFallsBackForCalls() {
        GlyphRule rule = new GlyphRule(true, null, null, GlyphAnimation.VOICE);
        assertEquals(GlyphAnimation.BREATHE, rule.lastingAnimationOrDefault(GlyphEvent.CALL));
        assertEquals(GlyphAnimation.VOICE, rule.lastingAnimationOrDefault(GlyphEvent.RECORDING));
    }

    @Test
    public void timerRuleFallsBackForCalls() {
        GlyphRule rule = new GlyphRule(true, null, null, GlyphAnimation.TIMER);
        assertEquals(GlyphAnimation.BREATHE, rule.lastingAnimationOrDefault(GlyphEvent.CALL));
        assertEquals(GlyphAnimation.TIMER, rule.lastingAnimationOrDefault(GlyphEvent.RECORDING));
    }

    @Test
    public void emptyRuleDefaultsForBoth() {
        GlyphRule rule = new GlyphRule(true, null);
        assertEquals(GlyphAnimation.BREATHE, rule.lastingAnimationOrDefault(GlyphEvent.CALL));
        assertEquals(GlyphAnimation.BREATHE, rule.lastingAnimationOrDefault(GlyphEvent.RECORDING));
    }

    @Test
    public void oneShotHasNoVoice() {
        assertFalse(GlyphAnimation.oneShot().contains(GlyphAnimation.VOICE));
        assertFalse(GlyphAnimation.oneShot().contains(GlyphAnimation.TIMER));
    }

    @Test
    public void voicePreviewUsesTheStandIn() {
        assertSame(GlyphEffects.VOICE_PREVIEW, GlyphAnimation.VOICE.previewLastingEffect());
        assertSame(GlyphEffects.RECORDING_TIMER_PREVIEW,
                GlyphAnimation.TIMER.previewLastingEffect());
        assertSame(GlyphEffects.BREATHE, GlyphAnimation.BREATHE.previewLastingEffect());
        assertEquals(-1, GlyphAnimation.VOICE.previewLastingEffect().durationMs());
    }

    @Test
    public void timerFillsOverTheFirstMinute() {
        GlyphChannel[] channels = GlyphChannel.layout(10);
        for (int i = 0; i < 5; i++) {
            assertEquals("channel " + i, GlyphEffects.MAX_BRIGHTNESS,
                    GlyphEffects.RECORDING_TIMER.brightness(30_000, channels[i]));
        }
        assertEquals(0, GlyphEffects.RECORDING_TIMER.brightness(30_000, channels[9]));
    }

    @Test
    public void timerBreathesAfterTheMinute() {
        GlyphChannel[] channels = GlyphChannel.layout(4);
        for (long t : new long[]{60_000, 60_750, 61_500, 90_000}) {
            for (GlyphChannel channel : channels) {
                int value = GlyphEffects.RECORDING_TIMER.brightness(t, channel);
                assertTrue("at " + t, value >= GlyphEffects.MAX_BRIGHTNESS * 70 / 100);
                assertTrue("at " + t, value <= GlyphEffects.MAX_BRIGHTNESS);
            }
        }
    }

    @Test
    public void timerPreviewShowsTheWholeMinute() {
        for (GlyphChannel channel : GlyphChannel.layout(4)) {
            assertEquals(GlyphEffects.MAX_BRIGHTNESS,
                    GlyphEffects.RECORDING_TIMER_PREVIEW.brightness(2400, channel));
        }
    }

    @Test
    public void timerLoopStartsOverEveryMinute() {
        for (GlyphChannel channel : GlyphChannel.layout(10)) {
            assertEquals("channel " + channel.index,
                    GlyphEffects.RECORDING_TIMER_LOOP.brightness(30_000, channel),
                    GlyphEffects.RECORDING_TIMER_LOOP.brightness(90_000, channel));
        }
        GlyphChannel last = GlyphChannel.layout(10)[9];
        assertEquals(0, GlyphEffects.RECORDING_TIMER_LOOP.brightness(60_000, last));
    }

    @Test
    public void nonLoopTimerStillBreathesAfterNinetySeconds() {
        for (GlyphChannel channel : GlyphChannel.layout(4)) {
            assertTrue(GlyphEffects.RECORDING_TIMER.brightness(90_000, channel)
                    >= GlyphEffects.MAX_BRIGHTNESS * 70 / 100);
        }
    }

    @Test
    public void timerLoopFlagPicksTheLoopVariant() {
        assertSame(GlyphEffects.RECORDING_TIMER_LOOP, GlyphAnimation.TIMER.lastingEffect(true));
        assertSame(GlyphEffects.RECORDING_TIMER, GlyphAnimation.TIMER.lastingEffect(false));
        assertSame(GlyphEffects.BREATHE, GlyphAnimation.BREATHE.lastingEffect(true));
        assertSame(GlyphEffects.RECORDING_TIMER_LOOP_PREVIEW,
                GlyphAnimation.TIMER.previewLastingEffect(true));
    }

    @Test
    public void everyLastingEffectRunsUntilStopped() {
        for (GlyphAnimation animation : GlyphAnimation.lasting(GlyphEvent.RECORDING)) {
            assertEquals(animation.id, -1, animation.lastingEffect().durationMs());
        }
        assertTrue(GlyphAnimation.lasting(GlyphEvent.RECORDING).contains(GlyphAnimation.VOICE));
    }

    @Test
    public void countFitsOnlyMessages() {
        assertTrue(GlyphAnimation.COUNT.fits(GlyphEvent.MESSAGE));
        assertFalse(GlyphAnimation.COUNT.fits(GlyphEvent.CALL));
        assertFalse(GlyphAnimation.COUNT.fits(GlyphEvent.RECORDING));
        List<GlyphAnimation> oneShot = GlyphAnimation.oneShot();
        assertEquals(GlyphAnimation.COUNT, oneShot.get(oneShot.size() - 1));
        assertFalse(GlyphAnimation.lasting(GlyphEvent.CALL).contains(GlyphAnimation.COUNT));
        assertFalse(GlyphAnimation.lasting(GlyphEvent.RECORDING).contains(GlyphAnimation.COUNT));
    }

    @Test
    public void countRuleFallsBackForLastingEvents() {
        GlyphRule rule = new GlyphRule(true, null, null, GlyphAnimation.COUNT);
        assertEquals(GlyphAnimation.BREATHE, rule.lastingAnimationOrDefault(GlyphEvent.CALL));
        assertEquals(GlyphAnimation.BREATHE, rule.lastingAnimationOrDefault(GlyphEvent.RECORDING));
        assertEquals(GlyphAnimation.COUNT, GlyphAnimation.fromId("count"));
    }

    @Test
    public void unreadCountOnlyChangesCount() {
        assertEquals(GlyphEffects.count(4).durationMs(),
                GlyphAnimation.COUNT.oneShotEffect(4).durationMs());
        assertEquals(GlyphEffects.count(GlyphEffects.COUNT_PREVIEW).durationMs(),
                GlyphAnimation.COUNT.oneShotEffect().durationMs());
        assertSame(GlyphAnimation.PULSE.oneShotEffect(), GlyphAnimation.PULSE.oneShotEffect(4));
    }
}
