package app.exteraless.keyring;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class PasswordDelayTest {

    private static final long[] SECONDS = {0, 0, 0, 0, 30, 60, 120, 240, 480, 960, 1920, 3600, 3600, 3600};

    private long now = 1_000_000;
    private int savedWrong;
    private long savedWait;

    private final PasswordDelay.Memory memory = new PasswordDelay.Memory() {
        @Override
        public int wrongPasswords() {
            return savedWrong;
        }

        @Override
        public long passwordWait() {
            return savedWait;
        }

        @Override
        public void setPasswords(int wrong, long waitMillis) {
            savedWrong = wrong;
            savedWait = waitMillis;
        }
    };

    @Test
    public void aTryThatCannotBeSavedIsNotGiven() {
        PasswordDelay delay = new PasswordDelay(new PasswordDelay.Memory() {
            @Override
            public int wrongPasswords() {
                return 0;
            }

            @Override
            public long passwordWait() {
                return 0;
            }

            @Override
            public void setPasswords(int wrong, long waitMillis) {
                throw new IllegalStateException();
            }
        }, () -> now);
        // The caller looks at the password only after this
        assertThrows(IllegalStateException.class, delay::wrong);
    }

    @Test
    public void waitsLongerAndLonger() {
        PasswordDelay delay = start();
        assertEquals(0, delay.left());
        for (long seconds : SECONDS) {
            delay.wrong();
            assertEquals(seconds * 1000, delay.left());
            if (seconds > 0) {
                now += seconds * 1000 - 1;
                assertEquals(1, delay.left());
                now++;
                assertEquals(0, delay.left());
            }
        }
    }

    @Test
    public void aNewProcessWaitsAgain() {
        PasswordDelay delay = start();
        wrong(delay, 6);
        now += 59_000;
        assertEquals(1000, delay.left());
        // After a restart of the phone the clock starts from zero
        for (long clock : new long[]{now, 0, now * 100}) {
            now = clock;
            PasswordDelay again = start();
            assertEquals(60_000, again.left());
            now += 59_000;
            assertEquals(1000, again.left());
        }
    }

    @Test
    public void aFinishedWaitIsForgottenButNotTheCount() {
        PasswordDelay delay = start();
        wrong(delay, 5);
        now += 30_000;
        assertEquals(0, delay.left());
        assertEquals(5, savedWrong);
        assertEquals(0, savedWait);
        PasswordDelay again = start();
        assertEquals(0, again.left());
        again.wrong();
        assertEquals(60_000, again.left());
    }

    @Test
    public void aRightPasswordStartsOver() {
        PasswordDelay delay = start();
        wrong(delay, 5);
        now += 30_000;
        delay.right();
        assertEquals(0, savedWrong);
        assertEquals(0, savedWait);
        wrong(delay, 4);
        assertEquals(0, delay.left());
        delay.wrong();
        assertEquals(30_000, delay.left());
    }

    @Test
    public void savesBeforeReturning() {
        PasswordDelay delay = start();
        for (int i = 0; i < SECONDS.length; i++) {
            delay.wrong();
            assertEquals(i + 1, savedWrong);
            assertEquals(SECONDS[i] * 1000, savedWait);
        }
    }

    @Test
    public void theCountDoesntOverflow() {
        savedWrong = Integer.MAX_VALUE;
        PasswordDelay delay = start();
        delay.wrong();
        assertEquals(Integer.MAX_VALUE, savedWrong);
        assertEquals(3_600_000, delay.left());
    }

    private PasswordDelay start() {
        return new PasswordDelay(memory, () -> now);
    }

    private static void wrong(PasswordDelay delay, int times) {
        for (int i = 0; i < times; i++) {
            delay.wrong();
        }
    }
}
