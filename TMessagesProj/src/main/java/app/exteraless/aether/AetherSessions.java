package app.exteraless.aether;

import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Which Telegram sessions have a key of Aether, and what happens to the key when a session ends.
 * Telegram's code talks to no other class about them.
 */
public final class AetherSessions {

    private AetherSessions() {
    }

    /** Made by this app, or known to Aether. */
    public static boolean isMauve(TLRPC.TL_authorization session, long userId, int appId, Set<String> refs) {
        return session.api_id == appId || isConnected(session, userId, refs);
    }

    /** @param refs what {@link #loadConnected} has brought */
    public static boolean isConnected(TLRPC.TL_authorization session, long userId, Set<String> refs) {
        String ref = refOf(session, userId);
        return ref != null && refs.contains(ref);
    }

    /** Null when Telegram didn't tell when the session began: it can't be told from others then. */
    static String refOf(TLRPC.TL_authorization session, long userId) {
        return session.date_created != 0 ? AetherSessionRef.of(userId, session.date_created, session.api_id) : null;
    }

    /** @param current the session of this phone, null when it isn't known */
    static Set<String> refsOf(AetherDevices devices, TLRPC.TL_authorization current, long userId) {
        Set<String> refs = new HashSet<>();
        for (AetherDevice device : devices.list) {
            if (!device.sessionRef.isEmpty()) {
                refs.add(device.sessionRef);
            } else if (device.current && current != null) {
                // Telegram didn't tell this phone its session while it was connecting
                refs.add(refOf(current, userId));
            }
        }
        refs.remove(null);
        return refs;
    }

    /** In the same order. */
    public static ArrayList<TLObject> onlyMauve(List<TLObject> sessions, long userId, int appId, Set<String> refs) {
        ArrayList<TLObject> mauve = new ArrayList<>();
        for (TLObject session : sessions) {
            if (session instanceof TLRPC.TL_authorization && isMauve((TLRPC.TL_authorization) session, userId, appId, refs)) {
                mauve.add(session);
            }
        }
        return mauve;
    }

    /** Whether this build has Aether at all. */
    public static boolean isAvailable() {
        return Aether.isConfigured();
    }

    /** Whether the account may look at its devices and revoke them. */
    public static boolean isConnected(int account) {
        return Aether.isConfigured() && AetherAccounts.get().isActive(userId(account));
    }

    /**
     * Asks which sessions have a key.
     *
     * @param current the session of this phone
     * @param done    on the UI thread. Gets nothing when the devices didn't come
     */
    public static void loadConnected(int account, TLRPC.TL_authorization current, Utilities.Callback<Set<String>> done) {
        long userId = userId(account);
        AetherConnector.devices(account, devices ->
                done.run(devices != null ? refsOf(devices, current, userId) : Collections.emptySet()));
    }

    // Call these only after Telegram has confirmed that the session is over. On the UI thread, silent

    public static void onEnded(int account, TLRPC.TL_authorization session) {
        long userId = userId(account);
        if (hasKey(userId)) {
            Aether.revocations().addSession(userId, refOf(session, userId));
            sendSoon(userId);
        }
    }

    public static void onEndedAllOthers(int account) {
        long userId = userId(account);
        if (hasKey(userId)) {
            Aether.revocations().addOthers(userId, now(account));
            sendSoon(userId);
        }
    }

    /**
     * Such a login can't be matched with a device, so everything that has connected since then goes.
     * Whoever loses a key without a reason connects again.
     *
     * @param date when the login happened
     */
    public static void onLoginDenied(int account, int date) {
        long userId = userId(account);
        if (hasKey(userId)) {
            Aether.revocations().addSince(userId, date, now(account));
            sendSoon(userId);
        }
    }

    static void onLogout(long userId) {
        Aether.revocations().onLogout(userId);
    }

    /** Revokes what is still queued. Blocks, and asks nothing when there is nothing to do. */
    static void sendQueued(long userId) {
        if (!Aether.isConfigured()) {
            return;
        }
        AetherState state = AetherAccounts.get().state(userId);
        if (state != AetherState.CONNECTED && state != AetherState.DEVICE_LIMIT) {
            // The server would refuse both requests
            return;
        }
        Aether.revocations().send(userId, new AetherRevocations.Server() {
            @Override
            public String deviceId() {
                return AetherAccounts.get().deviceId(userId);
            }

            @Override
            public AetherApi.Result<AetherDevices> devices() {
                return AetherConnector.request(userId, signer -> Aether.api().devices(signer));
            }

            @Override
            public AetherApi.Result<Boolean> revoke(String deviceId) {
                return AetherConnector.request(userId, signer -> Aether.api().revoke(signer, deviceId));
            }
        });
    }

    private static void sendSoon(long userId) {
        Aether.execute(() -> sendQueued(userId));
    }

    private static boolean hasKey(long userId) {
        return userId != 0 && Aether.isConfigured() && AetherAccounts.get().deviceId(userId) != null;
    }

    private static int now(int account) {
        // Not the clock of the phone: it is compared with what a server has written down
        return ConnectionsManager.getInstance(account).getCurrentTime();
    }

    private static long userId(int account) {
        return UserConfig.getInstance(account).getClientUserId();
    }
}
