package app.exteraless.aether;

import android.os.Bundle;
import android.os.SystemClock;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BulletinFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import app.exteraless.privacy.BotAccountRouter;

/** What the Aether page does with an account. UI thread in and out. */
public final class AetherConnector {

    private static final long REFRESH_INTERVAL = 10_000;
    /** Before the next try to revoke old keys, each longer than the last. Nobody waits for them. */
    private static final long[] PENDING_PAUSES = {30_000, 120_000, 600_000, 3_600_000};

    /** By user ID, in the time of {@link SystemClock#elapsedRealtime}. */
    private static final Map<Long, Long> refreshedAt = new HashMap<>();
    private static Runnable delayedRefresh;
    /** Who waits for the numbers that are on their way, by user and device ID. */
    private static final Map<String, List<Runnable>> overviewWaiting = new HashMap<>();
    private static final Runnable sendPendingRunnable = AetherConnector::sendPending;
    private static long pendingSentAt;
    private static int pendingFailures;

    /** Touch it only when Aether is configured. */
    private static final class Parts {
        static final AetherOldKeys oldKeys = new AetherOldKeys(Aether.preferences(), AetherAccounts.get(), Aether.keys(), Aether.api());
        static final AetherPairing pairing = new AetherPairing(AetherAccounts.get(), Aether.keys(), oldKeys, Aether.config().bot,
                new AetherPairing.Clock() {
                    @Override
                    public long now() {
                        return SystemClock.elapsedRealtime();
                    }

                    @Override
                    public void sleep(long millis) {
                        SystemClock.sleep(millis);
                    }
                });
        static final AetherHistory history = new AetherHistory(
                (userId, peer, messageId) -> request(userId, signer -> Aether.api().history(signer, peer, messageId)),
                Aether::execute, AndroidUtilities::runOnUIThread);
    }

    private static final class Server implements AetherPairing.Server {

        private final long userId;

        Server(long userId) {
            this.userId = userId;
        }

        @Override
        public AetherApi.Result<AetherApi.Registration> register(String publicKey, String sessionRef) {
            // An old key of this phone would take one of the account's places
            Parts.oldKeys.send();
            return Aether.api().register(new AetherHttp.Signer("", Aether.keys().get(userId)), publicKey, AetherPhoneName.get(),
                    BuildConfig.MAUVE_VERSION_STRING, sessionRef, language());
        }

        @Override
        public AetherApi.Result<AetherApi.Self> self() {
            AetherHttp.Signer signer = AetherAccounts.get().signer(userId);
            return signer != null ? Aether.api().self(signer) : AetherApi.Result.failure(AetherError.broken());
        }

        /** Two letters: the server doesn't know the variants. */
        private static String language() {
            String code = LocaleController.getLocaleStringIso639();
            return code.length() > 2 && !Character.isLetter(code.charAt(2)) ? code.substring(0, 2) : code;
        }
    }

    private AetherConnector() {
    }

    /** Call once, when the app has started. Without an account that uses Aether nothing is sent. */
    public static void start() {
        Aether.execute(() -> {
            if (!Aether.isConfigured()) {
                return;
            }
            AndroidUtilities.runOnUIThread(AetherConnector::watchConnection);
            for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
                long userId = userId(account);
                if (userId != 0) {
                    // Also takes the key out of Keystore before a screen needs it
                    AetherAccounts.get().state(userId);
                    Parts.pairing.resume(userId, new Server(userId));
                }
            }
            AndroidUtilities.runOnUIThread(AetherConnector::sendPending);
        });
    }

    private static void watchConnection() {
        // Every account reports its own connection, and often: all of that is one reason to try again
        NotificationCenter.NotificationCenterDelegate observer = (id, account, args) -> {
            if (ConnectionsManager.getInstance(account).getConnectionState() == ConnectionsManager.ConnectionStateConnected
                    && !Parts.oldKeys.isEmpty()) {
                planPending(PENDING_PAUSES[0]);
            }
        };
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            NotificationCenter.getInstance(account).addObserver(observer, NotificationCenter.didUpdateConnectionState);
        }
    }

    /** Revokes the keys that this phone gave up, and keeps trying until the server has answered about each. */
    static void sendPending() {
        AndroidUtilities.cancelRunOnUIThread(sendPendingRunnable);
        if (Parts.oldKeys.isEmpty()) {
            pendingFailures = 0;
            return;
        }
        pendingSentAt = SystemClock.elapsedRealtime();
        Aether.execute(() -> {
            Parts.oldKeys.send();
            AndroidUtilities.runOnUIThread(() -> {
                if (Parts.oldKeys.isEmpty()) {
                    pendingFailures = 0;
                } else {
                    planPending(PENDING_PAUSES[Math.min(pendingFailures++, PENDING_PAUSES.length - 1)]);
                }
            });
        });
    }

    /** @param pause since the last try */
    private static void planPending(long pause) {
        AndroidUtilities.cancelRunOnUIThread(sendPendingRunnable);
        AndroidUtilities.runOnUIThread(sendPendingRunnable, Math.max(0, pendingSentAt + pause - SystemClock.elapsedRealtime()));
    }

    /** Only ever because the person asked for it. */
    public static void connect(int account) {
        connect(account, userId(account));
    }

    private static void connect(int account, long userId) {
        // The slot may have got another account meanwhile
        if (userId == 0 || userId != userId(account) || !Aether.isConfigured()) {
            return;
        }
        // Lasts up to two minutes, too long for one of the shared threads
        new Thread(() -> {
            Parts.pairing.run(userId, new Server(userId), new TelegramPairing(account, userId));
            // An attempt without an end leaves a key to revoke
            AndroidUtilities.runOnUIThread(AetherConnector::sendPending);
        }, "aether-pairing").start();
    }

    /** @param done gets null when the devices didn't come */
    public static void devices(int account, Utilities.Callback<AetherDevices> done) {
        ask(userId(account), signer -> Aether.api().devices(signer), done);
    }

    /**
     * Makes room for this phone, and connecting goes on by itself then.
     *
     * @param done gets whether the device is gone
     */
    public static void revoke(int account, String deviceId, Utilities.Callback<Boolean> done) {
        long userId = userId(account);
        ask(userId, signer -> Aether.api().revoke(signer, deviceId), revoked -> {
            boolean success = Boolean.TRUE.equals(revoked);
            if (success) {
                connect(account, userId);
            }
            done.run(success);
        });
    }

    /** At once: the server hears about it as soon as it can. */
    public static void disconnect(int account) {
        long userId = userId(account);
        if (userId != 0 && Aether.isConfigured()) {
            Parts.oldKeys.disconnect(userId);
            // They belong to a connected account
            Aether.overviews().forget(userId);
            sendPending();
        }
    }

    /** Drops what is in memory, and revokes the key without holding the logout up. Call before the account is forgotten. */
    static void onLogout(long userId) {
        if (Aether.isConfigured()) {
            Parts.history.onLogout(userId);
        }
        String handle = Aether.isConfigured() ? Parts.oldKeys.setAside(userId) : null;
        if (handle != null) {
            Aether.execute(() -> Parts.oldKeys.sendOnce(handle));
        }
    }

    /** Asks the server for the state, at most every ten seconds: a request that comes sooner waits. */
    public static void refresh(int account) {
        if (delayedRefresh != null) {
            AndroidUtilities.cancelRunOnUIThread(delayedRefresh);
            delayedRefresh = null;
        }
        long userId = userId(account);
        AetherAccounts accounts = AetherAccounts.get();
        // At the device limit the server repeats itself until it forgets this phone, see devices()
        if (!Aether.isConfigured() || accounts.signer(userId) == null || accounts.isConnecting(userId)
                || accounts.state(userId) == AetherState.DEVICE_LIMIT) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        Long last = refreshedAt.get(userId);
        if (last != null && now - last < REFRESH_INTERVAL) {
            AndroidUtilities.runOnUIThread(delayedRefresh = () -> refresh(account), last + REFRESH_INTERVAL - now);
            return;
        }
        refreshedAt.put(userId, now);
        ask(userId, signer -> {
            AetherApi.Result<AetherApi.Self> answer = Aether.api().self(signer);
            if (answer.isSuccessful()) {
                accounts.onSelf(userId, answer.value);
            }
            return answer;
        }, self -> {
        });
    }

    /** The last numbers of the account, null when there were none. They may be old. */
    public static AetherOverview overview(int account) {
        return Aether.overviews().last(userId(account));
    }

    /**
     * Asks for the numbers, unless the last ones are fresh. They are in {@link #overview} then.
     *
     * @param done called after the answer, whether it worked or not. Never when nobody had to ask or the connection ended
     */
    public static void loadOverview(int account, Runnable done) {
        long userId = userId(account);
        if (!Aether.isConfigured() || !AetherAccounts.get().isActive(userId) || !Aether.overviews().isStale(userId)) {
            return;
        }
        // An answer to a key that is gone tells the next connection nothing
        String asked = userId + "_" + AetherAccounts.get().deviceId(userId);
        // The tab and a pushed page may both wait for the same answer
        List<Runnable> waiting = overviewWaiting.get(asked);
        if (waiting != null) {
            waiting.add(done);
            return;
        }
        overviewWaiting.put(asked, new ArrayList<>(Collections.singletonList(done)));
        ask(userId, signer -> {
            AetherApi.Result<AetherOverview> answer = Aether.api().overview(signer);
            if (answer.isSuccessful()) {
                AetherAccounts accounts = AetherAccounts.get();
                synchronized (accounts) {
                    // The account may have been disconnected or logged out meanwhile, and its numbers are forgotten
                    if (signer.deviceId.equals(accounts.deviceId(userId))) {
                        Aether.overviews().save(userId, answer.value);
                    }
                }
            }
            return answer;
        }, overview -> {
            List<Runnable> callbacks = overviewWaiting.remove(asked);
            if (asked.equals(userId + "_" + AetherAccounts.get().deviceId(userId))) {
                for (Runnable callback : callbacks) {
                    callback.run();
                }
            }
        });
    }

    /**
     * What a message said before it was edited. Offer it only for messages of {@link AetherChats#withHistory}.
     *
     * @param editDate of the message, 0 for none
     * @param done     called at once when the history is in memory
     * @return cancels it: done isn't called then
     */
    public static Runnable loadHistory(int account, long peer, int messageId, int editDate,
                                       Utilities.Callback<AetherApi.Result<AetherApi.History>> done) {
        return Parts.history.load(userId(account), peer, messageId, editDate, done);
    }

    /** What the settings screen works with, for one account and as long as the screen lives. */
    public static AetherSettingsEditor settingsEditor(int account, AetherSettingsEditor.Listener listener) {
        long userId = userId(account);
        return new AetherSettingsEditor(new AetherSettingsEditor.Server() {
            @Override
            public AetherApi.Result<AetherSettings> load() {
                return request(userId, signer -> Aether.api().settings(signer));
            }

            @Override
            public AetherApi.Result<AetherSettings> change(String field, Object value) {
                return request(userId, signer -> Aether.api().change(signer, field, value));
            }
        }, Aether::execute, AndroidUtilities::runOnUIThread, listener);
    }

    /** @param done gets null when it didn't work */
    private static <T> void ask(long userId, Function<AetherHttp.Signer, AetherApi.Result<T>> request, Utilities.Callback<T> done) {
        Aether.execute(() -> {
            T value = request(userId, request).value;
            AndroidUtilities.runOnUIThread(() -> done.run(value));
        });
    }

    /** Signs with the key of the account and tells its state how it went. Blocks. */
    private static <T> AetherApi.Result<T> request(long userId, Function<AetherHttp.Signer, AetherApi.Result<T>> request) {
        AetherHttp.Signer signer = AetherAccounts.get().signer(userId);
        if (signer == null) {
            return AetherApi.Result.failure(AetherError.broken());
        }
        AetherApi.Result<T> answer = request.apply(signer);
        AetherAccounts.get().report(userId, signer.deviceId, answer.error);
        return answer;
    }

    /** Opens the bot where the state of the account leads. */
    public static void openBot(BaseFragment fragment, int account) {
        openLink(fragment, account, AetherAccounts.get().link(userId(account)));
    }

    /**
     * Opens the bot in this account, whatever is set for other bots.
     *
     * @param link of the server. One that leads anywhere else opens the bot alone
     */
    public static void openLink(BaseFragment fragment, int account, String link) {
        AetherConfig config = Aether.config();
        if (config == null) {
            return;
        }
        // The person may buy a plan or top up there, and has to see it when they are back
        Aether.overviews().expire(userId(account));
        int start = AetherLinks.isAllowed(link, config.bot) ? link.indexOf('=') : -1;
        MessagesController controller = MessagesController.getInstance(account);
        controller.getUserNameResolver().resolve(config.bot, peerId -> {
            if (fragment.getParentActivity() == null || UserConfig.selectedAccount != account) {
                return;
            }
            TLRPC.User bot = peerId != null && peerId > 0 ? controller.getUser(peerId) : null;
            if (bot == null) {
                BulletinFactory.of(fragment).createErrorBulletin(LocaleController.getString(R.string.NoUsernameFound)).show();
                return;
            }
            Bundle args = new Bundle();
            args.putLong("user_id", bot.id);
            if (start >= 0) {
                args.putString("botUser", link.substring(start + 1));
            }
            BotAccountRouter.allowNextOpen(account, bot.id);
            fragment.presentFragment(new ChatActivity(args));
        });
    }

    private static long userId(int account) {
        return UserConfig.getInstance(account).getClientUserId();
    }
}
