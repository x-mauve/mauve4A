package app.exteraless.aether;

import android.os.SystemClock;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Brings deleted messages in the background, whether their chat is open or not. */
public final class AetherFeed {

    /** Opening the app needs the network more. */
    private static final long START_DELAY = 5_000;
    /** How many new messages an open chat gets from one pass. The others are there when it is opened again. */
    private static final int MAX_SHOWN = 200;

    private static final AetherRecheck recheck = new AetherRecheck();

    // UI thread only
    private static final Map<Long, Entry> entries = new HashMap<>();
    /** Where the feeds stand, by user ID, so that a screen doesn't have to read the disk. */
    private static final Map<Long, AetherCache.SyncState> states = new HashMap<>();
    /** Accounts of Telegram that have lost the network. */
    private static final Set<Integer> offline = new HashSet<>();
    /** Accounts of Telegram that are connecting anew. */
    private static final Set<Integer> connecting = new HashSet<>();

    /** A connected account. */
    private static final class Entry implements AetherSyncRunner.Host {
        final int account;
        final long userId;
        final String deviceId;
        final AetherSyncRunner runner = new AetherSyncRunner(this);
        private final Runnable timer = runner::onTimer;

        Entry(int account, long userId, String deviceId) {
            this.account = account;
            this.userId = userId;
            this.deviceId = deviceId;
        }

        /** Whether the slot still has the account, and the account this key. */
        boolean isValid() {
            return userId(account) == userId && AetherAccounts.get().isActive(userId)
                    && deviceId.equals(AetherAccounts.get().deviceId(userId));
        }

        @Override
        public long now() {
            return SystemClock.elapsedRealtime();
        }

        @Override
        public void setTimer(long delay) {
            cancelTimer();
            AndroidUtilities.runOnUIThread(timer, delay);
        }

        @Override
        public void cancelTimer() {
            AndroidUtilities.cancelRunOnUIThread(timer);
        }

        @Override
        public void startPass() {
            AetherChats.enqueue(userId, () -> {
                AetherSync.Pass pass = pass(userId, deviceId);
                AetherCache.SyncState state = readState(userId);
                AndroidUtilities.runOnUIThread(() -> onFinished(this, pass, state));
            });
            notifyChanged(account);
        }
    }

    private AetherFeed() {
    }

    /** Call once, when the app has started. Without an account that uses Aether nothing is sent. */
    public static void start() {
        Utilities.globalQueue.postRunnable(() -> {
            if (!Aether.isConfigured()) {
                return;
            }
            loadStates();
            AndroidUtilities.runOnUIThread(AetherFeed::watch);
            AndroidUtilities.runOnUIThread(() -> requestAll(AetherSyncSchedule.Reason.START), START_DELAY);
        });
    }

    /** Before a screen asks for them: opening the database takes a moment. */
    private static void loadStates() {
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            long userId = userId(account);
            if (userId != 0) {
                AetherCache.SyncState state = readState(userId);
                AndroidUtilities.runOnUIThread(() -> states.putIfAbsent(userId, state));
            }
        }
    }

    /** Call when the person is back in the app. */

    public static void onResume() {
        requestAll(AetherSyncSchedule.Reason.RESUME);
    }

    /** Call when Telegram has deleted something in a private chat. Any thread. */
    public static void onDeleted(int account) {
        request(account, AetherSyncSchedule.Reason.DELETED);
    }

    /** The same for what the person deletes: Telegram doesn't report it back. */
    public static void onDeleted(int account, long dialogId) {
        if (AetherChats.isSupported(dialogId, userId(account))) {
            onDeleted(account);
        }
    }

    /** The person wants it now. */
    public static void sync(int account) {
        request(account, AetherSyncSchedule.Reason.TAP);
    }

    private static void requestAll(AetherSyncSchedule.Reason reason) {
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            if (userId(account) != 0) {
                request(account, reason);
            }
        }
    }

    /** Any thread. An account that the server has shut out asks for its state instead, others do nothing. */
    static void request(int account, AetherSyncSchedule.Reason reason) {
        // The first look at an account waits for Keystore, which can be slow
        Utilities.globalQueue.postRunnable(() -> {
            if (!Aether.isConfigured()) {
                return;
            }
            long userId = userId(account);
            if (AetherAccounts.get().isActive(userId)) {
                AndroidUtilities.runOnUIThread(() -> {
                    Entry entry = entry(account);
                    if (entry != null) {
                        entry.runner.request(reason);
                    }
                });
            } else if (AetherAccounts.get().isShutOut(userId) && recheck.isDue(userId, reason, SystemClock.elapsedRealtime())) {
                AndroidUtilities.runOnUIThread(() -> AetherConnector.refresh(account));
            }
        });
    }

    /** UI thread. */
    public static AetherSyncStatus status(int account) {
        long userId = userId(account);
        boolean active = Aether.isConfigured() && AetherAccounts.get().isActive(userId);
        AetherCache.SyncState state = states.get(userId);
        if (state == null) {
            state = readState(userId);
            states.put(userId, state);
        }
        if (active && !Objects.equals(AetherAccounts.get().deviceId(userId), state.deviceId)) {
            // What another key has read doesn't make this one ready
            state = new AetherCache.SyncState(null, null, state.epoch, state.lastSuccessAt, false);
        }
        Entry entry = entries.get(userId);
        return AetherSyncStatus.of(active, entry != null && entry.runner.isBusy(), entry != null && entry.runner.isFailed(), state);
    }

    /**
     * Takes the server's messages off this phone and loads the recent ones again. The list of removed messages stays.
     *
     * @param done on the UI thread, after a pass that was running and the clearing
     */
    public static void clearCache(int account, Runnable done) {
        long userId = userId(account);
        AetherChats.enqueue(userId, () -> {
            try {
                if (RoomAetherCache.exists()) {
                    RoomAetherCache.get().clear(userId);
                }
            } catch (RuntimeException e) {
                logFailure("the cache wasn't cleared", e);
            }
            AetherCache.SyncState state = readState(userId);
            AndroidUtilities.runOnUIThread(() -> {
                states.put(userId, state);
                request(account, AetherSyncSchedule.Reason.CONNECTED);
                notifyChanged(account);
                done.run();
            });
        });
    }

    /** Unix seconds by the clock of the server, to compare with {@link AetherSyncStatus#lastSuccessAt}. */
    public static long now() {
        return Aether.isConfigured() ? Aether.api().now() : System.currentTimeMillis() / 1000;
    }

    /** @param done gets how many messages from the server are on this phone, on the UI thread */
    public static void loadCount(int account, Utilities.Callback<Integer> done) {
        long userId = userId(account);
        Utilities.globalQueue.postRunnable(() -> {
            int count = 0;
            try {
                count = RoomAetherCache.exists() ? RoomAetherCache.get().count(userId) : 0;
            } catch (RuntimeException e) {
                logFailure("deleted messages weren't counted", e);
            }
            int result = count;
            AndroidUtilities.runOnUIThread(() -> done.run(result));
        });
    }

    private static void watch() {
        NotificationCenter.getGlobalInstance().addObserver((id, account, args) -> onStatesChanged(), NotificationCenter.aetherStateDidChange);
        NotificationCenter.NotificationCenterDelegate observer = (id, account, args) -> onConnectionChanged(account);
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            NotificationCenter.getInstance(account).addObserver(observer, NotificationCenter.didUpdateConnectionState);
        }
    }

    private static void onStatesChanged() {
        for (Entry entry : new ArrayList<>(entries.values())) {
            if (!entry.isValid()) {
                drop(entry);
            }
        }
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            long userId = userId(account);
            if (userId != 0 && !entries.containsKey(userId)) {
                Entry entry = entry(account);
                if (entry != null) {
                    entry.runner.request(AetherSyncSchedule.Reason.CONNECTED);
                }
            }
        }
    }

    private static void onConnectionChanged(int account) {
        int state = ConnectionsManager.getInstance(account).getConnectionState();
        if (state == ConnectionsManager.ConnectionStateWaitingForNetwork) {
            offline.add(account);
        } else if (state == ConnectionsManager.ConnectionStateConnecting) {
            connecting.add(account);
        } else if (state == ConnectionsManager.ConnectionStateConnected) {
            boolean networkWasLost = offline.remove(account);
            boolean reconnected = connecting.remove(account);
            Entry entry = entries.get(userId(account));
            if (entry != null) {
                entry.runner.onConnected(networkWasLost, reconnected);
            } else if (networkWasLost) {
                request(account, AetherSyncSchedule.Reason.NETWORK);
            }
        }
    }

    /** Null when the account isn't connected. */
    private static Entry entry(int account) {
        long userId = userId(account);
        Entry entry = entries.get(userId);
        if (entry != null && !entry.isValid()) {
            drop(entry);
            entry = null;
        }
        String deviceId = AetherAccounts.get().deviceId(userId);
        if (entry == null && deviceId != null && AetherAccounts.get().isActive(userId)) {
            entry = new Entry(account, userId, deviceId);
            entries.put(userId, entry);
        }
        return entry;
    }

    private static void drop(Entry entry) {
        entry.runner.stop();
        entries.remove(entry.userId);
        states.remove(entry.userId);
        notifyChanged(entry.account);
    }

    private static AetherSync.Pass pass(long userId, String deviceId) {
        try {
            AetherSessions.sendQueued(userId);
            AetherFeedSource source = AetherFeedSource.of(AetherAccounts.get(), Aether.api(), userId);
            if (source != null && source.deviceId.equals(deviceId)) {
                return new AetherSync(RoomAetherCache.get(), Aether.api()::now).run(userId, deviceId, source);
            }
        } catch (RuntimeException e) {
            logFailure("a pass broke off", e);
        }
        return new AetherSync.Pass(Collections.emptySet(), false, AetherError.broken());
    }

    private static void onFinished(Entry entry, AetherSync.Pass pass, AetherCache.SyncState state) {
        if (entries.get(entry.userId) != entry) {
            return;
        }
        if (!entry.isValid()) {
            drop(entry);
            return;
        }
        states.put(entry.userId, state);
        if (!pass.peers.isEmpty()) {
            AetherEmptiedDialogs.refresh(entry.account, pass.peers);
            for (long peer : pass.peers) {
                if (AetherChats.isOpen(entry.account, peer)) {
                    AetherChats.showNew(entry.account, peer, pass.latest(peer, MAX_SHOWN));
                }
            }
        }
        entry.runner.onFinished(pass);
        notifyChanged(entry.account);
    }

    /** Any thread. */
    private static AetherCache.SyncState readState(long userId) {
        try {
            if (RoomAetherCache.exists()) {
                return RoomAetherCache.get().syncState(userId);
            }
        } catch (RuntimeException e) {
            logFailure("the state of the feed wasn't read", e);
        }
        return new AetherCache.SyncState(null, null, 0, 0, false);
    }

    private static void notifyChanged(int account) {
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.aetherSyncDidChange);
    }

    // Only the type: the text may name the row
    private static void logFailure(String what, RuntimeException e) {
        FileLog.e("aether: " + what + ": " + e.getClass().getSimpleName());
    }

    private static long userId(int account) {
        return UserConfig.getInstance(account).getClientUserId();
    }
}
