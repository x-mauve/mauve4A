package app.exteraless.aether;

import org.telegram.messenger.FileLog;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Connects this phone to the Aether account of a Telegram account: the server gives a code, the person's
 * own account sends it to the bot, and the server is asked until it says how that ended.
 *
 * Has no Android calls, so tests can run it.
 */
final class AetherPairing {

    interface Server {
        /** @param sessionRef empty when it isn't known */
        AetherApi.Result<AetherApi.Registration> register(String publicKey, String sessionRef);

        AetherApi.Result<AetherApi.Self> self();
    }

    enum Sent {
        OK,
        BOT_BLOCKED,
        FAILED
    }

    interface Telegram {
        /** Null when Telegram didn't return the session. */
        String sessionRef();

        /** Sends the code to the bot and hides the message. */
        Sent start(String bot, String startParam);
    }

    /** In milliseconds. */
    interface Clock {
        long now();

        void sleep(long millis);
    }

    private static final int QUICK_QUESTIONS = 10;
    private static final long QUICK_PAUSE = 1000;
    private static final long PAUSE = 3000;

    private final AetherAccounts accounts;
    private final AetherKeys keys;
    private final AetherOldKeys oldKeys;
    private final String bot;
    private final Clock clock;
    private final Set<Long> running = ConcurrentHashMap.newKeySet();

    /** @param bot the one of the build */
    AetherPairing(AetherAccounts accounts, AetherKeys keys, AetherOldKeys oldKeys, String bot, Clock clock) {
        this.accounts = accounts;
        this.keys = keys;
        this.oldKeys = oldKeys;
        this.bot = bot;
        this.clock = clock;
    }

    /** Blocks for up to the life of a code. Does nothing for an account that is connected or connecting. */
    void run(long userId, Server server, Telegram telegram) {
        if (!running.add(userId)) {
            return;
        }
        try {
            if (!accounts.isBound(userId)) {
                connect(userId, server, telegram);
            }
        } finally {
            running.remove(userId);
        }
    }

    private void connect(long userId, Server server, Telegram telegram) {
        // The phone may still be connected with it: after an attempt that was cut off, or when Keystore can't read it
        oldKeys.setAside(userId);
        accounts.onStarted(userId);
        String publicKey = keys.create(userId);
        if (publicKey == null) {
            accounts.onFailed(userId, AetherFailure.UNREACHABLE);
            return;
        }
        String sessionRef = telegram.sessionRef();
        AetherApi.Result<AetherApi.Registration> answer = server.register(publicKey, sessionRef != null ? sessionRef : "");
        if (!answer.isSuccessful()) {
            fail(userId, answer.error, AetherFailure.UNREACHABLE);
            return;
        }
        AetherApi.Registration registration = answer.value;
        if (!bot.equalsIgnoreCase(registration.bot)) {
            // The code opens the person's archive, so no other bot may see it
            FileLog.e("aether: the server named another bot");
            accounts.onFailed(userId, AetherFailure.UNREACHABLE);
            return;
        }
        accounts.onRegistered(userId, registration.deviceId);
        long expiresAt = clock.now() + registration.codeExpiresIn * 1000L;
        if (!accounts.isConnecting(userId)) {
            return;
        }
        switch (telegram.start(bot, registration.startParam)) {
            case OK:
                waitForTheBot(userId, server, registration.deviceId, expiresAt);
                break;
            case BOT_BLOCKED:
                accounts.onFailed(userId, null);
                break;
            case FAILED:
                // It may still have arrived
                oldKeys.setAside(userId, registration.deviceId);
                accounts.onFailed(userId, AetherFailure.NOT_DELIVERED);
                break;
        }
    }

    private void waitForTheBot(long userId, Server server, String deviceId, long expiresAt) {
        boolean answered;
        boolean expired;
        int asked = 0;
        do {
            clock.sleep(asked++ < QUICK_QUESTIONS ? QUICK_PAUSE : PAUSE);
            // Android may have frozen the app for longer than the code lives, so the last question comes after that
            expired = clock.now() >= expiresAt;
            // The account may have logged out
            if (!accounts.isConnecting(userId)) {
                return;
            }
            AetherApi.Result<AetherApi.Self> answer = server.self();
            answered = answer.isSuccessful();
            if (answered) {
                accounts.onSelf(userId, answer.value);
                if (!accounts.isConnecting(userId)) {
                    return;
                }
            } else if (answer.error.kind == AetherError.Kind.UNKNOWN_DEVICE || answer.error.kind == AetherError.Kind.UPDATE_REQUIRED) {
                // The server restarted and forgot the code, or this version is too old for it
                fail(userId, answer.error, AetherFailure.EXPIRED);
                return;
            } else if (answer.error.kind == AetherError.Kind.KEY) {
                fail(userId, answer.error, AetherFailure.UNREACHABLE);
                return;
            }
            // After any other error the code is still good
        } while (!expired);
        if (!answered) {
            // The bot may have connected this phone, and it would take one of the places for a month
            oldKeys.setAside(userId, deviceId);
        }
        accounts.onFailed(userId, AetherFailure.EXPIRED);
    }

    private void fail(long userId, AetherError error, AetherFailure failure) {
        if (error.kind == AetherError.Kind.UPDATE_REQUIRED) {
            accounts.report(userId, accounts.deviceId(userId), error);
        } else {
            accounts.onFailed(userId, failure);
        }
    }

    /** Call after a start: asks once how an attempt ended that the app was closed in. */
    void resume(long userId, Server server) {
        String deviceId = accounts.deviceId(userId);
        if (!accounts.hasOpenAttempt(userId) || deviceId == null) {
            return;
        }
        AetherApi.Result<AetherApi.Self> answer = server.self();
        if (answer.isSuccessful()) {
            accounts.onSelf(userId, answer.value);
        } else {
            accounts.report(userId, deviceId, answer.error);
            if (answer.error.kind != AetherError.Kind.UNKNOWN_DEVICE) {
                oldKeys.setAside(userId, deviceId);
            }
        }
        accounts.dropOpenAttempt(userId, deviceId);
    }
}
