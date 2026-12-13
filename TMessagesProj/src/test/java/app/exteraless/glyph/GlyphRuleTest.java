package app.exteraless.glyph;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import org.junit.Test;

public class GlyphRuleTest {

    private static final GlyphChannel SINGLE = GlyphChannel.layout(1)[0];

    private static GlyphRule rule(GlyphAnimation message, GlyphAnimation lasting,
                                  GlyphBrightness brightness, GlyphSpeed messageSpeed,
                                  GlyphSpeed lastingSpeed, int repeats) {
        return new GlyphRule(true, null, message, lasting, brightness, false,
                messageSpeed, lastingSpeed, repeats);
    }

    @Test
    public void defaultRuleKeepsTheEffect() {
        GlyphRule rule = new GlyphRule(true, null, GlyphAnimation.FADE, GlyphAnimation.BREATHE);
        assertEquals(1, rule.repeats);
        assertNull(rule.messageSpeed);
        assertNull(rule.lastingSpeed);
        assertSame(GlyphAnimation.FADE.oneShotEffect(), rule.messageEffect(1));
        assertSame(GlyphAnimation.BREATHE.lastingEffect(), rule.lastingEffect(GlyphEvent.CALL));
    }

    @Test
    public void repeatsAreClamped() {
        assertEquals(1, rule(null, null, null, null, null, 0).repeats);
        assertEquals(3, rule(null, null, null, null, null, 9).repeats);
    }

    @Test
    public void messageEffectAppliesSpeedThenRepeats() {
        GlyphRule rule = rule(GlyphAnimation.PULSE, null, null, GlyphSpeed.of(20), null, 2);
        long d = GlyphAnimation.PULSE.oneShotEffect().durationMs();
        long fast = (d * 10 + 19) / 20;
        assertEquals(fast * 2 + GlyphEffects.REPEAT_GAP_MS, rule.messageEffect(1).durationMs());
    }

    @Test
    public void countIgnoresRepeats() {
        GlyphRule rule = rule(GlyphAnimation.COUNT, null, null, null, null, 3);
        assertEquals(GlyphEffects.count(2).durationMs(), rule.messageEffect(2).durationMs());
    }

    @Test
    public void matrixCountEffectHoldsTheNumberAtRuleBrightness() {
        GlyphRule rule = rule(GlyphAnimation.COUNT, null, GlyphBrightness.of(30),
                GlyphSpeed.of(20), null, 3);
        GlyphEffect effect = rule.matrixCountEffect();
        assertEquals(2500, effect.durationMs());
        assertEquals(GlyphEffects.MAX_BRIGHTNESS * 30 / 100, effect.brightness(1000, SINGLE));
    }

    @Test
    public void speedIsIgnoredForVoiceTimerAndSolid() {
        GlyphSpeed slow = GlyphSpeed.of(3);
        assertSame(GlyphAnimation.VOICE.lastingEffect(),
                rule(null, GlyphAnimation.VOICE, null, null, slow, 1)
                        .lastingEffect(GlyphEvent.RECORDING));
        assertSame(GlyphAnimation.TIMER.lastingEffect(),
                rule(null, GlyphAnimation.TIMER, null, null, slow, 1)
                        .lastingEffect(GlyphEvent.RECORDING));
        assertSame(GlyphAnimation.SOLID.lastingEffect(),
                rule(null, GlyphAnimation.SOLID, null, null, slow, 1)
                        .lastingEffect(GlyphEvent.CALL));
    }

    @Test
    public void lastingEffectUsesLastingSpeed() {
        GlyphRule rule = rule(GlyphAnimation.FADE, GlyphAnimation.BREATHE, null,
                GlyphSpeed.of(20), GlyphSpeed.of(5), 1);
        GlyphEffect breathe = GlyphAnimation.BREATHE.lastingEffect();
        assertEquals(breathe.brightness(100, SINGLE),
                rule.lastingEffect(GlyphEvent.CALL).brightness(200, SINGLE));
    }

    @Test
    public void effectiveBasicSnapsToSteps() {
        GlyphRule exact = rule(GlyphAnimation.PULSE, GlyphAnimation.BREATHE, GlyphBrightness.of(37),
                GlyphSpeed.of(13), GlyphSpeed.of(1), 3);
        GlyphRule basic = exact.effective(false);
        assertEquals(30, basic.brightness.percent);
        assertEquals(16, basic.messageSpeed.tenths);
        assertEquals(6, basic.lastingSpeed.tenths);
        assertEquals(1, basic.repeats);
        assertSame(exact, exact.effective(true));
    }

    @Test
    public void effectiveBasicKeepsUnsetFieldsUnset() {
        GlyphRule basic = new GlyphRule(true, null, GlyphAnimation.PULSE, null).effective(false);
        assertNull(basic.brightness);
        assertNull(basic.messageSpeed);
        assertNull(basic.lastingSpeed);
        assertEquals(GlyphAnimation.PULSE, basic.messageAnimation);
    }

    @Test
    public void previewOfCountShowsTheStandIn() {
        GlyphRule rule = rule(GlyphAnimation.COUNT, null, null, null, null, 1);
        assertEquals(GlyphEffects.count(GlyphEffects.COUNT_PREVIEW).durationMs(),
                rule.previewEffect(GlyphEvent.MESSAGE).durationMs());
    }

    @Test
    public void previewOfVoiceShowsTheStandIn() {
        GlyphRule rule = rule(null, GlyphAnimation.VOICE, null, null, null, 1);
        assertSame(GlyphAnimation.VOICE.previewLastingEffect(),
                rule.previewEffect(GlyphEvent.RECORDING));
    }

    @Test
    public void lastingBrightnessFollowsMessageBrightnessByDefault() {
        GlyphRule rule = rule(GlyphAnimation.FADE, GlyphAnimation.BREATHE, GlyphBrightness.of(40),
                null, null, 1);
        assertNull(rule.lastingBrightness);
        assertEquals(40, rule.lastingBrightnessOrDefault().percent);
        GlyphEffect breathe = GlyphAnimation.BREATHE.lastingEffect();
        assertEquals(breathe.brightness(300, SINGLE) * 40 / 100,
                rule.lastingEffect(GlyphEvent.CALL).brightness(300, SINGLE));
    }

    @Test
    public void lastingEffectUsesLastingBrightness() {
        GlyphRule rule = new GlyphRule(true, null, GlyphAnimation.FADE, GlyphAnimation.BREATHE,
                null, false, null, null, 1, GlyphBrightness.of(50));
        GlyphEffect breathe = GlyphAnimation.BREATHE.lastingEffect();
        assertEquals(breathe.brightness(300, SINGLE) * 50 / 100,
                rule.lastingEffect(GlyphEvent.CALL).brightness(300, SINGLE));
        // Messages keep their own (default, full) brightness.
        assertSame(GlyphAnimation.FADE.oneShotEffect(), rule.messageEffect(1));
    }

    @Test
    public void effectiveBasicDropsLastingBrightness() {
        GlyphRule exact = new GlyphRule(true, null, GlyphAnimation.PULSE, GlyphAnimation.BREATHE,
                GlyphBrightness.of(37), false, null, null, 1, GlyphBrightness.of(80));
        GlyphRule basic = exact.effective(false);
        assertNull(basic.lastingBrightness);
        assertEquals(30, basic.lastingBrightnessOrDefault().percent);
        assertEquals(80, exact.effective(true).lastingBrightness.percent);
    }

    @Test
    public void matrixSceneKeepsIconsForMessagesAndCalls() {
        GlyphRule rule = new GlyphRule(true, null);
        assertSame(GlyphMatrixScene.ICON, rule.matrixScene(GlyphEvent.MESSAGE, false));
        assertSame(GlyphMatrixScene.ICON, rule.matrixScene(GlyphEvent.CALL, true));
    }

    @Test
    public void matrixSceneOnlyChangesRecordingAnimations() {
        GlyphRule rule = new GlyphRule(true, null);
        assertSame(GlyphMatrixScene.ICON, rule.matrixScene(GlyphEvent.RECORDING, false));
        assertEquals(GlyphMatrixScene.Kind.VOICE,
                rule(null, GlyphAnimation.VOICE, null, null, null, 1)
                        .matrixScene(GlyphEvent.RECORDING, false).kind);
        assertEquals(GlyphMatrixScene.Kind.TIMER,
                rule(null, GlyphAnimation.TIMER, null, null, null, 1)
                        .matrixScene(GlyphEvent.RECORDING, false).kind);
    }

    @Test
    public void matrixScenePreviewUsesTheVoiceStandIn() {
        GlyphRule rule = rule(null, GlyphAnimation.VOICE, null, null, null, 1);
        assertSame(GlyphEffects.VOICE_PREVIEW, rule.matrixScene(GlyphEvent.RECORDING, true).level);
        assertSame(GlyphEffects.VOICE, rule.matrixScene(GlyphEvent.RECORDING, false).level);
    }

    @Test
    public void matrixSceneBrightnessDimsTheLightButNotTheLevel() {
        GlyphRule rule = rule(null, GlyphAnimation.VOICE, GlyphBrightness.of(50), null, null, 1);
        GlyphMatrixScene scene = rule.matrixScene(GlyphEvent.RECORDING, false);
        assertSame(GlyphEffects.VOICE, scene.level);
        assertEquals(GlyphEffects.MAX_BRIGHTNESS * 50 / 100,
                scene.light.brightness(0, SINGLE));
    }
}
