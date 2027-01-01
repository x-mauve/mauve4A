package app.exteraless.keyring;

/** Makes guessing the master password slow. Thread safe. */
final class PasswordDelay {

    private static final int FREE = 4;
    private static final long FIRST_WAIT = 30_000;
    private static final long LONGEST_WAIT = 3_600_000;
    // The first wait doubled this many times is already over the longest one
    private static final int MAX_DOUBLINGS = 7;

    /** Survives the process. */
    interface Memory {
        int wrongPasswords();

        long passwordWait();

        void setPasswords(int wrong, long waitMillis);
    }

    private final Memory memory;
    private final KeyringClock clock;

    private int wrong;
    private long wait;
    private long waitingSince;

    PasswordDelay(Memory memory, KeyringClock clock) {
        this.memory = memory;
        this.clock = clock;
        wrong = memory.wrongPasswords();
        // Nobody knows how long the process was dead, so the wait starts again in full
        wait = memory.passwordWait();
        waitingSince = clock.elapsed();
    }

    /** Milliseconds until the next try, 0 when it's allowed now. */
    synchronized long left() {
        if (wait == 0) {
            return 0;
        }
        long left = wait - (clock.elapsed() - waitingSince);
        if (left > 0) {
            return left;
        }
        wait = 0;
        memory.setPasswords(wrong, 0);
        return 0;
    }

    /** Saves before it returns, so closing the app right after a wrong password doesn't help. */
    synchronized void wrong() {
        if (wrong < Integer.MAX_VALUE) {
            wrong++;
        }
        wait = waitAfter(wrong);
        waitingSince = clock.elapsed();
        memory.setPasswords(wrong, wait);
    }

    synchronized void right() {
        wrong = 0;
        wait = 0;
        memory.setPasswords(0, 0);
    }

    private static long waitAfter(int wrong) {
        if (wrong <= FREE) {
            return 0;
        }
        return Math.min(FIRST_WAIT << Math.min(wrong - FREE - 1, MAX_DOUBLINGS), LONGEST_WAIT);
    }
}
