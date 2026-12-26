package app.exteraless.aether;

import android.content.SharedPreferences;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Keys of other devices that have to go because their Telegram sessions have ended. Written down first and
 * kept until the server has answered, so a lost connection or a restart changes nothing. Any thread.
 */
final class AetherRevocations {

    /** What a pass asks, with the key of the account. */
    interface Server {
        /** Whether it is the device of this phone, whatever the server says. */
        boolean isThisPhone(String deviceId);

        AetherApi.Result<AetherDevices> devices();

        AetherApi.Result<Boolean> revoke(String deviceId);
    }

    private static final String KEY_QUEUE = "queue_";
    private static final String SESSION = "session:";
    private static final String CONNECTED = "connected:";

    /** How far the clocks of Telegram and Aether may be apart, in seconds. */
    private static final long CLOCK_DIFFERENCE = 60;

    private final SharedPreferences preferences;
    /** Accounts with a pass that is running, and with what the next one asks if it is wanted already. */
    private final Set<Long> running = new HashSet<>();
    private final Map<Long, Server> next = new HashMap<>();

    AetherRevocations(SharedPreferences preferences) {
        this.preferences = preferences;
    }

    void addSession(long userId, String ref) {
        // Every device that didn't know its session has an empty one
        if (ref != null && !ref.isEmpty()) {
            add(userId, SESSION + ref);
        }
    }

    /** Every other device that was connected by then. A later one belongs to a session that is alive. */
    void addOthers(long userId, long until) {
        add(userId, connected(0, until));
    }

    /**
     * Every other device that was connected while a session was there.
     *
     * @param until when the session has ended: it may take long until this is sent, and more phones may connect
     */
    void addSince(long userId, long from, long until) {
        add(userId, connected(from - CLOCK_DIFFERENCE, until));
    }

    /**
     * Blocks, unless a pass of the account is running: that one goes round again then, and this returns at once.
     * Without anything queued nothing is asked. What failed stays queued.
     */
    void send(long userId, Server server) {
        synchronized (this) {
            if (!running.add(userId)) {
                next.put(userId, server);
                return;
            }
        }
        boolean finished = false;
        try {
            while (server != null) {
                pass(userId, server);
                server = next(userId);
            }
            finished = true;
        } finally {
            if (!finished) {
                stop(userId);
            }
        }
    }

    /** Null when nobody has asked for another pass. The next one to ask runs it then. */
    private synchronized Server next(long userId) {
        Server server = next.remove(userId);
        if (server == null) {
            running.remove(userId);
        }
        return server;
    }

    private synchronized void stop(long userId) {
        next.remove(userId);
        running.remove(userId);
    }

    private void pass(long userId, Server server) {
        Set<String> entries = entries(userId);
        if (entries.isEmpty()) {
            return;
        }
        AetherApi.Result<AetherDevices> devices = server.devices();
        if (!devices.isSuccessful()) {
            return;
        }
        Set<String> failed = new HashSet<>();
        for (AetherDevice device : devices.value.list) {
            if (device.current || server.isThisPhone(device.id)) {
                continue;
            }
            // The account may have logged out meanwhile
            entries.retainAll(entries(userId));
            Set<String> matching = matching(entries, device);
            if (matching.isEmpty()) {
                continue;
            }
            AetherApi.Result<Boolean> result = server.revoke(device.id);
            if (!result.isSuccessful()) {
                if (!isAboutOneDevice(result.error)) {
                    // The others would meet the same. What is revoked already isn't listed again
                    return;
                }
                failed.addAll(matching);
            }
        }
        entries.removeAll(failed);
        remove(userId, entries);
    }

    synchronized void onLogout(long userId) {
        preferences.edit().remove(KEY_QUEUE + userId).apply();
    }

    /** Not about the connection, this phone, or its account. */
    private static boolean isAboutOneDevice(AetherError error) {
        return error.kind == AetherError.Kind.SERVER || error.kind == AetherError.Kind.BAD_REQUEST;
    }

    private static String connected(long from, long until) {
        return CONNECTED + from + ":" + until;
    }

    private static Set<String> matching(Set<String> entries, AetherDevice device) {
        Set<String> matching = new HashSet<>();
        for (String entry : entries) {
            if (matches(entry, device)) {
                matching.add(entry);
            }
        }
        return matching;
    }

    private static boolean matches(String entry, AetherDevice device) {
        if (entry.startsWith(CONNECTED)) {
            String[] range = entry.substring(CONNECTED.length()).split(":");
            return device.createdAt >= Long.parseLong(range[0]) && device.createdAt <= Long.parseLong(range[1]);
        }
        return entry.equals(SESSION + device.sessionRef);
    }

    /** A copy: the set of the preferences must not be changed. */
    private synchronized Set<String> entries(long userId) {
        return new HashSet<>(preferences.getStringSet(KEY_QUEUE + userId, new HashSet<>()));
    }

    private synchronized void add(long userId, String entry) {
        Set<String> entries = entries(userId);
        if (entries.add(entry)) {
            save(userId, entries);
        }
    }

    private synchronized void remove(long userId, Set<String> done) {
        Set<String> entries = entries(userId);
        if (entries.removeAll(done)) {
            save(userId, entries);
        }
    }

    private void save(long userId, Set<String> entries) {
        preferences.edit().putStringSet(KEY_QUEUE + userId, entries.isEmpty() ? null : entries).apply();
    }
}
