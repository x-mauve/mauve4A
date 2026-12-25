package app.exteraless.aether;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Runs the passes
 of one account: never two at once, and nothing that was asked for meanwhile gets lost.
 * On one thread.
 */
final class AetherSyncRunner {

    interface Host {
        /** Milliseconds of a clock that also runs while the phone sleeps. */
        long now();

        /** Calls {@link #onTimer} later, instead of what was set before. */
        void setTimer(long delay);

        void cancelTimer();

        /** Elsewhere, and calls {@link #onFinished} in the end. */
        void startPass();
    }

    private static final long NONE = -1;
    /** In seconds. Longer than that the page doesn't pretend to be syncing. */
    private static final int SHORT_WAIT = 60;
    /** Timers go by another clock, and may be a little early by the one of the host. */
    private static final long EARLY = 50;

    private final Host host;
    private final AetherSyncSchedule schedule = new AetherSyncSchedule();

    private boolean stopped;
    private boolean running;
    /** Why the running pass was started. */
    private AetherSyncSchedule.Reason reason;
    /** When the next pass is due, {@link #NONE} without one. */
    private long plannedAt = NONE;
    /** From then on a pass has what Telegram reported last, {@link #NONE} when a pass has it already. */
    private long deletionReadyAt = NONE;
    /** Asked for while a pass was running, maybe too late for it. */
    private final Set<AetherSyncSchedule.Reason> askedMeanwhile = EnumSet.noneOf(AetherSyncSchedule.Reason.class);

    private boolean failed;
    private boolean waitingForNetwork;
    /** The last pass stopped halfway, and the next one goes on in a moment. */
    private boolean goingOn;

    AetherSyncRunner(Host host) {
        this.host = host;
    }

    void request(AetherSyncSchedule.Reason reason) {
        if (stopped) {
            return;
        }
        if (reason == AetherSyncSchedule.Reason.DELETED) {
            deletionReadyAt = host.now() + AetherSyncSchedule.AFTER_DELETION;
        }
        if (running) {
            // A tap is answered by the pass that runs, and a deletion has its own mark
            if (reason != AetherSyncSchedule.Reason.TAP && reason != AetherSyncSchedule.Reason.DELETED) {
                askedMeanwhile.add(reason);
            }
            return;
        }
        long delay = schedule.delay(reason, host.now());
        if (delay == 0) {
            start(reason);
        } else if (delay != AetherSyncSchedule.NEVER) {
            plan(delay);
        }
    }

    /**
     * Call when Telegram is connected. It says so often, also when nothing had been wrong, and it tells nothing
     * about the server of Aether.
     *
     * @param networkWasLost the phone had no network
     * @param reconnected    Telegram had to connect anew
     */
    void onConnected(boolean networkWasLost, boolean reconnected) {
        if (networkWasLost) {
            request(AetherSyncSchedule.Reason.NETWORK);
        } else if (reconnected && waitingForNetwork) {
            // Maybe the network was gone without the phone noticing. As careful as with somebody who opens the app
            request(AetherSyncSchedule.Reason.RESUME);
        } else {
            wake();
        }
    }

    void onTimer() {
        start(AetherSyncSchedule.Reason.TIMER);
    }

    /** Runs what is overdue: timers stand still while the phone sleeps. */
    void wake() {
        if (plannedAt != NONE && host.now() >= plannedAt) {
            start(AetherSyncSchedule.Reason.TIMER);
        }
    }

    void onFinished(AetherSync.Pass pass) {
        if (stopped) {
            return;
        }
        running = false;
        // A long feed runs into the limit of the server, which is over in a moment
        boolean slowedDown = pass.error != null && pass.error.kind == AetherError.Kind.RATE_LIMITED
                && pass.error.retryAfterSeconds > 0 && pass.error.retryAfterSeconds <= SHORT_WAIT;
        failed = pass.error != null && !slowedDown;
        waitingForNetwork = pass.error != null && pass.error.kind == AetherError.Kind.NETWORK;
        goingOn = pass.more || slowedDown;
        plan(schedule.finished(reason, pass, host.now()));
        List<AetherSyncSchedule.Reason> asked = new ArrayList<>(askedMeanwhile);
        askedMeanwhile.clear();
        if (deletionReadyAt != NONE) {
            request(AetherSyncSchedule.Reason.DELETED);
        }
        for (AetherSyncSchedule.Reason reason : asked) {
            request(reason);
        }
    }

    /** For good. A pass that is running has nobody to tell anymore. */
    void stop() {
        stopped = true;
        running = false;
        goingOn = false;
        plannedAt = NONE;
        host.cancelTimer();
    }

    /** A pass is running, or the next part of a long feed is about to. */
    boolean isBusy() {
        return running || goingOn;
    }

    /** The last pass ended with an error. */
    boolean isFailed() {
        return failed;
    }

    private void plan(long delay) {
        long now = host.now();
        long at = now + delay;
        // A timer that is overdue stood still while the phone slept, and nobody knows when it fires
        if (plannedAt == NONE || plannedAt <= now || at < plannedAt) {
            plannedAt = at;
            host.setTimer(delay);
        }
    }

    private void start(AetherSyncSchedule.Reason reason) {
        if (stopped || running) {
            return;
        }
        host.cancelTimer();
        plannedAt = NONE;
        running = true;
        if (deletionReadyAt != NONE && host.now() >= deletionReadyAt - EARLY) {
            deletionReadyAt = NONE;
            this.reason = AetherSyncSchedule.Reason.DELETED;
        } else {
            this.reason = reason;
        }
        host.startPass();
    }
}
