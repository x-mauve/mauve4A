package app.exteraless.glyph;

final class GlyphEffects {

    static final int MAX_BRIGHTNESS = 4095;

    /** Dim glow in silence, so it's clear the recording is still running. */
    static final int VOICE_FLOOR = MAX_BRIGHTNESS / 10;

    private static final long PULSE_RAMP_MS = 300;
    private static final long PULSE_GAP_MS = 120;
    private static final long PULSE_FLASH_MS = PULSE_RAMP_MS * 2;
    private static final long PULSE_TOTAL_MS = PULSE_FLASH_MS * 2 + PULSE_GAP_MS;

    private static final long BREATHE_RAMP_MS = 750;

    private static final long BLINK_STEP_MS = 150;
    private static final int BLINK_COUNT = 3;
    private static final long BLINK_TOTAL_MS = BLINK_STEP_MS * 2 * BLINK_COUNT;

    private static final long HEARTBEAT_FIRST_RAMP_MS = 100;
    private static final long HEARTBEAT_GAP_MS = 120;
    private static final long HEARTBEAT_SECOND_RAMP_MS = 250;
    private static final long HEARTBEAT_SECOND_START_MS =
            HEARTBEAT_FIRST_RAMP_MS * 2 + HEARTBEAT_GAP_MS;
    private static final long HEARTBEAT_TOTAL_MS = HEARTBEAT_SECOND_START_MS + HEARTBEAT_SECOND_RAMP_MS * 2;

    private static final long FADE_MS = 1200;

    private static final long BRIGHTNESS_FLASH_MS = 600;
    private static final long BRIGHTNESS_FLASH_RAMP_MS = 60;

    /** Pause between two runs of a repeated message animation. */
    static final long REPEAT_GAP_MS = 300;
    /** Most runs a message animation plays. */
    static final int REPEATS_MAX = 3;

    private static final long FILL_RISE_MS = 800;
    private static final long FILL_HOLD_MS = 250;
    private static final long FILL_FADE_MS = 450;
    private static final long FILL_TOTAL_MS = FILL_RISE_MS + FILL_HOLD_MS + FILL_FADE_MS;
    private static final long FILL_LOOP_GAP_MS = 300;
    private static final long FILL_LOOP_MS = FILL_TOTAL_MS + FILL_LOOP_GAP_MS;

    /** Most flashes Count plays, so a busy chat does not light the glyphs for long. */
    static final int COUNT_MAX = 5;
    private static final long COUNT_ON_MS = 200;
    private static final long COUNT_OFF_MS = 250;
    private static final long COUNT_RAMP_MS = 40;
    /** Flashes the editor previews, since it has no unread messages to count. */
    static final int COUNT_PREVIEW = 3;
    // Count as the Glyph Matrix shows it: a 200 ms flash is too short to read a
    // number, so the number is held up for two and a half seconds.
    private static final long COUNT_HOLD_MS = 2500;
    private static final long COUNT_HOLD_RISE_MS = 200;
    private static final long COUNT_HOLD_FALL_MS = 300;

    private static final long TIMER_BREATHE_MS = 1500;
    /** How far the breathe after the first minute dips, in percent. */
    private static final int TIMER_BREATHE_DIP = 30;

    private static final long WAVE_PASS_MS = 1000;
    private static final int WAVE_PASSES = 2;
    /** Length of the rise ahead of the crest and of the tail behind it, as parts of the strip. */
    private static final double WAVE_FRONT = 0.1;
    private static final double WAVE_TAIL = 0.4;
    /** The crest starts before the first channel and ends past the last, so every pass is dark at both ends. */
    private static final double WAVE_HEAD_START = -WAVE_FRONT;
    private static final double WAVE_HEAD_END = 1 + WAVE_TAIL;

    private static final long CHASE_STEP_MS = 150;
    private static final int CHASE_STEPS = 12;

    private static final long PING_PONG_LEG_MS = 500;
    private static final long PING_PONG_TRIP_MS = PING_PONG_LEG_MS * 2;
    private static final int PING_PONG_TRIPS = 2;
    private static final long PING_PONG_TOTAL_MS = PING_PONG_TRIP_MS * PING_PONG_TRIPS;
    /** Half-width of the lit spot, as parts of the strip. */
    private static final double PING_PONG_RADIUS = 0.15;
    private static final long PING_PONG_FADE_MS = 150;

    private static final long SPARKLE_SLOT_MS = 240;
    private static final int SPARKLE_SLOTS = 8;
    /** One extra slot covers the largest per-channel offset, so every twinkle finishes. */
    private static final long SPARKLE_TOTAL_MS = (SPARKLE_SLOTS + 1) * SPARKLE_SLOT_MS;
    private static final long SPARKLE_RAMP_MS = SPARKLE_SLOT_MS / 2;
    /** Percent of slots in which a channel twinkles on its own, outside its turn. */
    private static final int SPARKLE_CHANCE = 35;

    /** Four syllables a second is about the pace of speech. */
    private static final long VOICE_SYLLABLE_MS = 250;
    private static final long VOICE_GAP_MS = 70;
    private static final long VOICE_RAMP_MS = 30;
    /** Quietest syllable peak, as percent of full brightness. */
    private static final int VOICE_PEAK_MIN = 45;

    /** Two flashes with a short gap, for one-off events. */
    static final GlyphEffect PULSE = new GlyphEffect() {
        @Override
        public long durationMs() {
            return PULSE_TOTAL_MS;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0 || tMs >= PULSE_TOTAL_MS) {
                return 0;
            }
            if (tMs < PULSE_FLASH_MS) {
                return triangle(tMs, PULSE_RAMP_MS);
            }
            long second = tMs - PULSE_FLASH_MS - PULSE_GAP_MS;
            return second < 0 ? 0 : triangle(second, PULSE_RAMP_MS);
        }
    };

    /** Hard on and off three times, for one-off events. */
    static final GlyphEffect BLINK = new GlyphEffect() {
        @Override
        public long durationMs() {
            return BLINK_TOTAL_MS;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0 || tMs >= BLINK_TOTAL_MS) {
                return 0;
            }
            return tMs % (BLINK_STEP_MS * 2) < BLINK_STEP_MS ? MAX_BRIGHTNESS : 0;
        }
    };

    /** A short beat, a short gap, then a long beat, for one-off events. */
    static final GlyphEffect HEARTBEAT = new GlyphEffect() {
        @Override
        public long durationMs() {
            return HEARTBEAT_TOTAL_MS;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0 || tMs >= HEARTBEAT_TOTAL_MS) {
                return 0;
            }
            if (tMs < HEARTBEAT_FIRST_RAMP_MS * 2) {
                return triangle(tMs, HEARTBEAT_FIRST_RAMP_MS);
            }
            if (tMs < HEARTBEAT_SECOND_START_MS) {
                return 0;
            }
            return triangle(tMs - HEARTBEAT_SECOND_START_MS, HEARTBEAT_SECOND_RAMP_MS);
        }
    };

    /** Full brightness at once, then an ease-out decay, for one-off events. */
    static final GlyphEffect FADE = new GlyphEffect() {
        @Override
        public long durationMs() {
            return FADE_MS;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0 || tMs >= FADE_MS) {
                return 0;
            }
            long left = FADE_MS - tMs;
            return (int) (MAX_BRIGHTNESS * left * left / (FADE_MS * FADE_MS));
        }
    };

    /** A short full-brightness flash with soft edges, for the brightness slider. */
    static final GlyphEffect BRIGHTNESS_FLASH = new GlyphEffect() {
        @Override
        public long durationMs() {
            return BRIGHTNESS_FLASH_MS;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0 || tMs >= BRIGHTNESS_FLASH_MS) {
                return 0;
            }
            long ramp = Math.min(tMs, BRIGHTNESS_FLASH_MS - tMs);
            if (ramp >= BRIGHTNESS_FLASH_RAMP_MS) {
                return MAX_BRIGHTNESS;
            }
            return (int) (MAX_BRIGHTNESS * ramp / BRIGHTNESS_FLASH_RAMP_MS);
        }
    };

    /**
     * Plays a one-shot effect {@code times} times with a short dark pause between
     * runs. Endless effects and a single run return the effect itself.
     */
    static GlyphEffect repeat(GlyphEffect effect, int times) {
        int runs = Math.min(times, REPEATS_MAX);
        long duration = effect.durationMs();
        if (runs <= 1 || duration < 0) {
            return effect;
        }
        long period = duration + REPEAT_GAP_MS;
        long total = runs * duration + (runs - 1) * REPEAT_GAP_MS;
        return new GlyphEffect() {
            @Override
            public long durationMs() {
                return total;
            }

            @Override
            public int brightness(long tMs, GlyphChannel channel) {
                if (tMs < 0 || tMs >= total) {
                    return 0;
                }
                long local = tMs % period;
                return local < duration ? effect.brightness(local, channel) : 0;
            }
        };
    }

    /** Endless slow fade in and out, for events that last. */
    static final GlyphEffect BREATHE = new GlyphEffect() {
        @Override
        public long durationMs() {
            return -1;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0) {
                return 0;
            }
            return triangle(tMs % (BREATHE_RAMP_MS * 2), BREATHE_RAMP_MS);
        }
    };

    /** Constant full brightness until stopped, for events that last. */
    static final GlyphEffect SOLID = new GlyphEffect() {
        @Override
        public long durationMs() {
            return -1;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            return tMs < 0 ? 0 : MAX_BRIGHTNESS;
        }
    };

    /** A crest running over all channels twice, for one-off events. */
    static final GlyphEffect WAVE = new GlyphEffect() {
        @Override
        public long durationMs() {
            return WAVE_PASS_MS * WAVE_PASSES;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0 || tMs >= WAVE_PASS_MS * WAVE_PASSES) {
                return 0;
            }
            return wave(tMs, channel, PULSE);
        }
    };

    /** A crest running over all channels forever, for events that last. */
    static final GlyphEffect WAVE_LOOP = new GlyphEffect() {
        @Override
        public long durationMs() {
            return -1;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0) {
                return 0;
            }
            return wave(tMs, channel, BREATHE);
        }
    };

    /** Whole zones lighting up one after another, for one-off events. */
    static final GlyphEffect CHASE = new GlyphEffect() {
        @Override
        public long durationMs() {
            return CHASE_STEP_MS * CHASE_STEPS;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0 || tMs >= CHASE_STEP_MS * CHASE_STEPS) {
                return 0;
            }
            return chase(tMs, channel, true, PULSE);
        }
    };

    /** Whole zones lighting up one after another forever, for events that last. */
    static final GlyphEffect CHASE_LOOP = new GlyphEffect() {
        @Override
        public long durationMs() {
            return -1;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0) {
                return 0;
            }
            return chase(tMs, channel, false, BREATHE);
        }
    };

    /** A light walking to the last channel and back twice, for one-off events. */
    static final GlyphEffect PING_PONG = new GlyphEffect() {
        @Override
        public long durationMs() {
            return PING_PONG_TOTAL_MS;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0 || tMs >= PING_PONG_TOTAL_MS) {
                return 0;
            }
            return pingPong(tMs, channel, true);
        }
    };

    /** A light walking to the last channel and back forever, for events that last. */
    static final GlyphEffect PING_PONG_LOOP = new GlyphEffect() {
        @Override
        public long durationMs() {
            return -1;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0) {
                return 0;
            }
            return pingPong(tMs, channel, false);
        }
    };

    /** Random twinkles over all channels, for one-off events. */
    static final GlyphEffect SPARKLE = new GlyphEffect() {
        @Override
        public long durationMs() {
            return SPARKLE_TOTAL_MS;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0 || tMs >= SPARKLE_TOTAL_MS) {
                return 0;
            }
            return sparkle(tMs, channel, true);
        }
    };

    /** Random twinkles over all channels forever, for events that last. */
    static final GlyphEffect SPARKLE_LOOP = new GlyphEffect() {
        @Override
        public long durationMs() {
            return -1;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0) {
                return 0;
            }
            return sparkle(tMs, channel, false);
        }
    };

    /** Channels filling up from the first to the last, then fading, for one-off events. */
    static final GlyphEffect FILL = new GlyphEffect() {
        @Override
        public long durationMs() {
            return FILL_TOTAL_MS;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (channel.count <= 1) {
                return PULSE.brightness(tMs, channel);
            }
            if (tMs < 0 || tMs >= FILL_TOTAL_MS) {
                return 0;
            }
            if (tMs < FILL_RISE_MS) {
                double x = (double) tMs / FILL_RISE_MS;
                return fill(1 - (1 - x) * (1 - x), channel);
            }
            if (tMs < FILL_RISE_MS + FILL_HOLD_MS) {
                return fill(1, channel);
            }
            long left = FILL_TOTAL_MS - tMs;
            return (int) ((long) fill(1, channel) * left * left / (FILL_FADE_MS * FILL_FADE_MS));
        }
    };

    /** The Fill cycle with a dark gap between passes, for events that last. */
    static final GlyphEffect FILL_LOOP = new GlyphEffect() {
        @Override
        public long durationMs() {
            return -1;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (channel.count <= 1) {
                return BREATHE.brightness(tMs, channel);
            }
            if (tMs < 0) {
                return 0;
            }
            return FILL.brightness(tMs % FILL_LOOP_MS, channel);
        }
    };

    /** The effects for 1..COUNT_MAX flashes, built once so a message allocates nothing. */
    private static final GlyphEffect[] COUNT_EFFECTS = new GlyphEffect[COUNT_MAX];

    static {
        for (int i = 0; i < COUNT_MAX; i++) {
            COUNT_EFFECTS[i] = newCount(i + 1);
        }
    }

    /** One short flash per unread message, for messages. */
    static GlyphEffect count(int flashes) {
        return COUNT_EFFECTS[Math.max(1, Math.min(COUNT_MAX, flashes)) - 1];
    }

    /**
     * Whole-strip flashes with dark gaps, so they are easy to count. Every
     * channel lights at once: counting needs no position effect.
     */
    private static GlyphEffect newCount(int flashes) {
        long duration = flashes * COUNT_ON_MS + (flashes - 1) * COUNT_OFF_MS;
        long step = COUNT_ON_MS + COUNT_OFF_MS;
        return new GlyphEffect() {
            @Override
            public long durationMs() {
                return duration;
            }

            @Override
            public int brightness(long tMs, GlyphChannel channel) {
                if (tMs < 0 || tMs >= duration) {
                    return 0;
                }
                long local = tMs % step;
                if (local >= COUNT_ON_MS) {
                    return 0;
                }
                long ramp = Math.min(local, COUNT_ON_MS - local);
                if (ramp >= COUNT_RAMP_MS) {
                    return MAX_BRIGHTNESS;
                }
                return (int) (MAX_BRIGHTNESS * ramp / COUNT_RAMP_MS);
            }
        };
    }

    /** A number held at full brightness, for Count on the Glyph Matrix. */
    static final GlyphEffect COUNT_HOLD = new GlyphEffect() {
        @Override
        public long durationMs() {
            return COUNT_HOLD_MS;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0 || tMs >= COUNT_HOLD_MS) {
                return 0;
            }
            if (tMs < COUNT_HOLD_RISE_MS) {
                return (int) (MAX_BRIGHTNESS * tMs / COUNT_HOLD_RISE_MS);
            }
            long left = COUNT_HOLD_MS - tMs;
            if (left > COUNT_HOLD_FALL_MS) {
                return MAX_BRIGHTNESS;
            }
            return (int) (MAX_BRIGHTNESS * left / COUNT_HOLD_FALL_MS);
        }
    };

    /**
     * Channels filling over fullMs, then breathing until the recording stops.
     * With loop, the fill starts over every fullMs and never breathes.
     */
    static GlyphEffect timer(long fullMs, boolean loop) {
        return new GlyphEffect() {
            @Override
            public long durationMs() {
                return -1;
            }

            @Override
            public int brightness(long tMs, GlyphChannel channel) {
                if (tMs < 0) {
                    return 0;
                }
                if (loop) {
                    long local = tMs % fullMs;
                    if (channel.count <= 1) {
                        return VOICE_FLOOR
                                + (int) ((MAX_BRIGHTNESS - VOICE_FLOOR) * local / fullMs);
                    }
                    return fill((double) local / fullMs, channel);
                }
                if (tMs < fullMs) {
                    if (channel.count <= 1) {
                        return VOICE_FLOOR
                                + (int) ((MAX_BRIGHTNESS - VOICE_FLOOR) * tMs / fullMs);
                    }
                    return fill((double) tMs / fullMs, channel);
                }
                long phase = (tMs - fullMs) % TIMER_BREATHE_MS;
                int dip = triangle(phase, TIMER_BREATHE_MS / 2);
                int percent = 100 - TIMER_BREATHE_DIP * dip / MAX_BRIGHTNESS;
                return MAX_BRIGHTNESS * percent / 100;
            }
        };
    }

    /** The recording timer, full after a minute. */
    static final GlyphEffect RECORDING_TIMER = timer(60_000, false);

    /** A sped-up minute for the three-second editor preview. */
    static final GlyphEffect RECORDING_TIMER_PREVIEW = timer(2_400, false);

    /** The recording timer starting over every minute. */
    static final GlyphEffect RECORDING_TIMER_LOOP = timer(60_000, true);

    /** A sped-up loop for the three-second editor preview. */
    static final GlyphEffect RECORDING_TIMER_LOOP_PREVIEW = timer(1_200, true);

    /** The microphone level on every channel, for recording. */
    static GlyphEffect voice(GlyphVoiceLevel level) {
        return new GlyphEffect() {
            @Override
            public long durationMs() {
                return -1;
            }

            @Override
            public int brightness(long tMs, GlyphChannel channel) {
                return VOICE_FLOOR
                        + Math.round((MAX_BRIGHTNESS - VOICE_FLOOR) * level.current());
            }
        };
    }

    /** The live microphone level, for recording. */
    static final GlyphEffect VOICE = voice(GlyphVoiceLevel.SHARED);

    /** A synthetic speech stand-in for the editor, which cannot hear the microphone. */
    static final GlyphEffect VOICE_PREVIEW = new GlyphEffect() {
        @Override
        public long durationMs() {
            return -1;
        }

        @Override
        public int brightness(long tMs, GlyphChannel channel) {
            if (tMs < 0) {
                return VOICE_FLOOR;
            }
            long syllable = tMs / VOICE_SYLLABLE_MS;
            long local = tMs % VOICE_SYLLABLE_MS;
            if (local < VOICE_GAP_MS) {
                return VOICE_FLOOR;
            }
            long length = VOICE_SYLLABLE_MS - VOICE_GAP_MS;
            long burst = local - VOICE_GAP_MS;
            int percent = VOICE_PEAK_MIN
                    + noise(syllable, 7) % (100 - VOICE_PEAK_MIN + 1);
            int peak = VOICE_FLOOR + (MAX_BRIGHTNESS - VOICE_FLOOR) * percent / 100;
            long ramp = Math.min(VOICE_RAMP_MS, length / 2);
            long level;
            if (burst < ramp) {
                level = burst * 1000 / ramp;
            } else if (length - burst < ramp) {
                level = (length - burst) * 1000 / ramp;
            } else {
                level = 1000;
            }
            return VOICE_FLOOR + (int) ((peak - VOICE_FLOOR) * level / 1000);
        }
    };

    /** The voice level on the 0..1 scale the recording bars draw from. */
    static float voiceLevel(GlyphEffect voice, long tMs) {
        int value = voice.brightness(tMs, null);
        float level = (float) (value - VOICE_FLOOR) / (MAX_BRIGHTNESS - VOICE_FLOOR);
        return Math.max(0f, Math.min(1f, level));
    }

    /**
     * A bar filling from the first channel. The lit part covers progress of
     * the strip, and the channel at the front carries the fraction, so the bar
     * grows smoothly. Ignores zone borders, as Wave does.
     */
    private static int fill(double progress, GlyphChannel channel) {
        double lit = progress * channel.count;
        if (lit <= channel.index) {
            return 0;
        }
        if (lit >= channel.index + 1) {
            return MAX_BRIGHTNESS;
        }
        return (int) (MAX_BRIGHTNESS * (lit - channel.index));
    }

    /** Linear rise to full brightness over rampMs, then a fall back to zero of the same length. */
    private static int triangle(long tMs, long rampMs) {
        long phase = tMs <= rampMs ? tMs : rampMs * 2 - tMs;
        if (phase <= 0) {
            return 0;
        }
        return (int) (MAX_BRIGHTNESS * phase / rampMs);
    }

    /**
     * A crest with a tail behind it, moving from the first channel to the
     * last over one pass, ignoring zone borders. A single channel has no
     * direction, so it gets the fallback that suits the kind.
     */
    private static int wave(long tMs, GlyphChannel channel, GlyphEffect fallback) {
        if (channel.count <= 1) {
            return fallback.brightness(tMs, channel);
        }
        double passTime = tMs % WAVE_PASS_MS;
        double head = WAVE_HEAD_START
                + (WAVE_HEAD_END - WAVE_HEAD_START) * passTime / WAVE_PASS_MS;
        double p = channel.position;
        double d = head - p;
        double level;
        if (d > -WAVE_FRONT && d < 0) {
            level = 1 + d / WAVE_FRONT;
        } else if (d >= 0 && d < WAVE_TAIL) {
            double fall = 1 - d / WAVE_TAIL;
            level = fall * fall;
        } else {
            return 0;
        }
        return (int) (MAX_BRIGHTNESS * level);
    }

    /**
     * Hard on and off, one zone at a time, with no fade. A one-shot chase plays
     * whole passes only; a single zone has no chase, so it gets the fallback.
     */
    private static int chase(long tMs, GlyphChannel channel, boolean oneShot,
                             GlyphEffect fallback) {
        if (channel.segmentCount <= 1) {
            return fallback.brightness(tMs, channel);
        }
        long step = tMs / CHASE_STEP_MS;
        if (oneShot && step >= wholePassSteps(channel.segmentCount)) {
            return 0;
        }
        return channel.segment == step % channel.segmentCount ? MAX_BRIGHTNESS : 0;
    }

    /**
     * Independent twinkles. Every slot lights at least one channel, so short
     * strips never go dark for long. The randomness is a hash of the slot and
     * the channel, which keeps every frame repeatable. A single channel has
     * nothing to alternate with, so it gets the fallback that suits the kind.
     */
    private static int sparkle(long tMs, GlyphChannel channel, boolean oneShot) {
        if (channel.count <= 1) {
            return (oneShot ? PULSE : BREATHE).brightness(tMs, channel);
        }
        long local = tMs - noise(-1, channel.index) % SPARKLE_SLOT_MS;
        if (local < 0) {
            return 0;
        }
        long slot = local / SPARKLE_SLOT_MS;
        if (oneShot && slot >= SPARKLE_SLOTS) {
            return 0;
        }
        boolean lit = channel.index == noise(slot, -1) % channel.count
                || noise(slot, channel.index) % 100 < SPARKLE_CHANCE;
        return lit ? triangle(local % SPARKLE_SLOT_MS, SPARKLE_RAMP_MS) : 0;
    }

    /** Hash of a slot and a channel, in 0..Integer.MAX_VALUE. */
    private static int noise(long slot, int channel) {
        long h = slot * 0x9E3779B97F4A7C15L + channel * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (int) (h & 0x7FFFFFFF);
    }

    /**
     * A lit spot running from the first channel to the last and back, ignoring
     * zone borders, so the path carries on across them. A single channel has no
     * direction, so it gets the fallback that suits the kind.
     */
    private static int pingPong(long tMs, GlyphChannel channel, boolean oneShot) {
        if (channel.count <= 1) {
            return (oneShot ? PULSE : BREATHE).brightness(tMs, channel);
        }
        long phase = tMs % PING_PONG_TRIP_MS;
        long leg = phase <= PING_PONG_LEG_MS ? phase : PING_PONG_TRIP_MS - phase;
        double spot = (double) leg / PING_PONG_LEG_MS;
        // At least one channel wide keeps the spot continuous on short strips.
        double radius = Math.max(1.0 / (channel.count - 1), PING_PONG_RADIUS);
        double d = Math.abs(channel.position - spot);
        if (d >= radius) {
            return 0;
        }
        double level = 1 - d / radius;
        if (oneShot) {
            // Fade at both ends so the one-shot starts and ends dark.
            if (tMs < PING_PONG_FADE_MS) {
                level *= (double) tMs / PING_PONG_FADE_MS;
            } else if (PING_PONG_TOTAL_MS - tMs < PING_PONG_FADE_MS) {
                level *= (double) (PING_PONG_TOTAL_MS - tMs) / PING_PONG_FADE_MS;
            }
        }
        return (int) (MAX_BRIGHTNESS * level);
    }

    /** Steps a one-shot chase runs: whole passes only, so it never stops mid-pass. */
    private static long wholePassSteps(int segmentCount) {
        if (segmentCount > CHASE_STEPS) {
            return CHASE_STEPS;
        }
        return (CHASE_STEPS / segmentCount) * segmentCount;
    }

    private GlyphEffects() {
    }
}
